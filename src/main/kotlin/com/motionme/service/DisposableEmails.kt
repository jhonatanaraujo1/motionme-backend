package com.motionme.service

/** Dominios de email descartavel mais comuns: nao dao direito a previa gratis (contas em massa). Lista curta e conservadora. */
object DisposableEmails {
    private val DOMAINS = setOf(
        "mailinator.com", "guerrillamail.com", "guerrillamail.net", "10minutemail.com", "10minutemail.net", "tempmail.com", "temp-mail.org",
        "temp-mail.io", "yopmail.com", "yopmail.fr", "trashmail.com", "throwawaymail.com", "getnada.com", "sharklasers.com", "maildrop.cc",
        "dispostable.com", "fakeinbox.com", "mailnesia.com", "mintemail.com", "mohmal.com", "emailondeck.com", "tempail.com", "burnermail.io",
        "moakt.com", "spamgourmet.com", "mytemp.email", "tmpmail.org", "tmpmail.net", "discard.email", "inboxkitten.com",
    )

    fun isDisposable(email: String): Boolean {
        val domain = email.substringAfterLast('@', "").trim().lowercase()
        return domain.isNotEmpty() && DOMAINS.any { domain == it || domain.endsWith(".$it") }
    }
}
