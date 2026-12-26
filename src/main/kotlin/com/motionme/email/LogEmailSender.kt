package com.motionme.email

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component

/** SOMENTE dev (EMAIL_PROVIDER=log): imprime o e-mail no log para testar o fluxo sem provedor. Bloqueado em prod. */
@Component
@ConditionalOnProperty(prefix = "app.email", name = ["provider"], havingValue = "log")
class LogEmailSender : EmailSender {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun send(to: String, subject: String, text: String, html: String?) {
        log.info("[DEV EMAIL] to={} subject={}\n{}", to, subject, text)
    }
}
