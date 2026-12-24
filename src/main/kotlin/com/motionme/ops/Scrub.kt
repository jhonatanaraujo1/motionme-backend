package com.motionme.ops

/** Tira dados pessoais e segredos de textos que ficam guardados para o Ops (mensagens de erro). */
object Scrub {
    private val EMAIL = Regex("[^\\s<>\"'`(),;:=]+@[^\\s<>\"'`(),;:]+")
    private val AUTH = Regex("(?i)\\b(bearer|key|basic)\\s+[A-Za-z0-9._:~+/=-]{12,}")
    private val JWT = Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9._-]+")
    private val PREFIXED_KEY = Regex("\\b(?:sk|pk|rk|whsec|re)_[A-Za-z0-9_]{8,}")
    private val NAMED = Regex("(?i)\\b(token|secret|password|api[_-]?key|code)=[^\\s&]+")
    /** Links assinados levam a assinatura na query: fica so o caminho. */
    private val QUERY = Regex("(https?://[^\\s?]+)\\?\\S+")

    fun text(raw: String, max: Int): String = raw
        .replace(QUERY, "$1?...").replace(JWT, "***").replace(AUTH, "$1 ***").replace(PREFIXED_KEY, "***")
        .replace(NAMED, "$1=***").replace(EMAIL, "***@***").replace(Regex("\\s+"), " ").trim().take(max)

    /** a***@dominio.pt: chega para perceber de quem se trata sem guardar o endereco. */
    fun email(address: String): String {
        val at = address.lastIndexOf('@')
        if (at <= 0) return "***"
        return (address.take(1) + "***" + address.substring(at)).take(120)
    }
}
