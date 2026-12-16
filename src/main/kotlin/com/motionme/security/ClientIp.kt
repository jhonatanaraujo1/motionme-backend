package com.motionme.security

import jakarta.servlet.http.HttpServletRequest
import java.net.InetAddress
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * IP do cliente para limites e prova de consentimento (SEC-04). Atras de Vercel->Railway o `remoteAddr` seria sempre o do
 * proxy. O BFF assina o IP que o Vercel viu (HMAC-SHA256 com segredo partilhado): so um IP assinado e aceite, entao um
 * cliente nao consegue forjar o cabecalho. Sem segredo configurado ou assinatura invalida usa-se o `remoteAddr`.
 * IPv6 agregado em /64 (um atacante com um /64 nao contorna o limite mudando de endereco).
 */
class ClientIp(private val sharedSecret: String) {
    fun of(req: HttpServletRequest): String {
        val signed = req.getHeader(IP_HEADER)
        val sig = req.getHeader(SIG_HEADER)
        val raw = if (sharedSecret.length >= 32 && signed != null && sig != null && valid(signed, sig)) signed else req.remoteAddr
        return normalize(raw)
    }

    private fun valid(ip: String, sig: String): Boolean =
        MessageDigest.isEqual(hmac(ip).toByteArray(), sig.lowercase().toByteArray())

    private fun hmac(ip: String): String =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(sharedSecret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            doFinal(ip.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        }

    companion object {
        const val IP_HEADER = "X-MM-Client-IP"
        const val SIG_HEADER = "X-MM-Client-Sig"

        fun normalize(raw: String): String {
            if (!raw.contains(':')) return raw
            return try {
                val b = InetAddress.getByName(raw).address
                if (b.size == 16) b.take(8).joinToString("") { "%02x".format(it) } + "::/64" else raw
            } catch (e: Exception) {
                raw
            }
        }
    }
}
