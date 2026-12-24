package com.motionme.ops

import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/** Registo de cada email tentado: tipo, destinatario mascarado e se saiu. Nunca o corpo (leva links e codigos de acesso). */
@Component
class EmailLog(private val jdbc: JdbcClient) {
    private val log = LoggerFactory.getLogger(javaClass)

    /** Nunca lanca: falhar a estatistica nao pode parecer uma falha de envio. */
    fun record(kind: String, to: String, error: String?) {
        try {
            jdbc.sql("INSERT INTO email_log (kind, recipient, status, error) VALUES (:k, :r, :s, :e)")
                .param("k", kind).param("r", Scrub.email(to)).param("s", if (error == null) "SENT" else "FAILED")
                .param("e", error?.let { Scrub.text(it, 300) }).update()
        } catch (e: Exception) {
            log.warn("event=email_log_failed reason={}", e.javaClass.simpleName)
        }
    }

    @Scheduled(fixedDelay = 24 * 3_600_000L, initialDelay = 1_200_000)
    fun purge() {
        try {
            jdbc.sql("DELETE FROM email_log WHERE created_at < now() - interval '90 days'").update()
        } catch (e: Exception) {
            log.warn("event=email_log_purge_failed reason={}", e.javaClass.simpleName)
        }
    }
}
