package com.motionme.service

import com.motionme.exception.BadRequestException

/** Validacao e normalizacao de dados portugueses. A mascara do ecra e so conforto: a verdade e validada aqui. */
object PtValidators {
    private val MOBILE = Regex("^9[1236][0-9]{7}$")
    private val NAME = Regex("^[\\p{L}][\\p{L} '.\\-]{1,118}[\\p{L}.]$")

    /** Aceita "912 345 678", "+351 912345678", "00351912345678". Devolve "+351912345678" ou null se vazio. */
    fun phone(raw: String?): String? {
        val digits = raw?.filter { it.isDigit() || it == '+' }?.takeIf { it.isNotEmpty() } ?: return null
        val national = when {
            digits.startsWith("+351") -> digits.drop(4)
            digits.startsWith("00351") -> digits.drop(5)
            else -> digits
        }
        if (!MOBILE.matches(national)) throw BadRequestException("phone: invalid Portuguese mobile number", "INVALID_PHONE")
        return "+351$national"
    }

    /** NIF de pessoa singular/coletiva: 9 digitos, prefixo valido e digito de controlo (modulo 11). */
    fun nif(raw: String?): String? {
        val d = raw?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() } ?: return null
        if (d.length != 9 || !validNif(d)) throw BadRequestException("nif: invalid NIF", "INVALID_NIF")
        return d
    }

    fun validNif(d: String): Boolean {
        if (d.length != 9 || !d.all { it.isDigit() }) return false
        val okPrefix = d[0] in "1235689" || d.startsWith("45") || d.startsWith("70") || d.startsWith("71") ||
            d.startsWith("72") || d.startsWith("74") || d.startsWith("75") || d.startsWith("77") || d.startsWith("78") ||
            d.startsWith("79") || d.startsWith("90") || d.startsWith("91") || d.startsWith("98") || d.startsWith("99")
        if (!okPrefix) return false
        val sum = (0..7).sumOf { (d[it] - '0') * (9 - it) }
        val check = (11 - sum % 11).let { if (it >= 10) 0 else it }
        return check == d[8] - '0'
    }

    fun fullName(raw: String?): String {
        val n = raw?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
        if (!NAME.matches(n) || !n.contains(' ')) throw BadRequestException("fullName: enter first and last name", "INVALID_NAME")
        return n
    }
}
