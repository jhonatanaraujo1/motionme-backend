package com.motionme.service

import com.motionme.email.EmailService
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service

/**
 * Avisa por email quando o video fica pronto. Mensagem de servico: nao leva o video nem a imagem, so o link para a biblioteca.
 * Idempotente: o job e reservado (ready_notified_at) de forma atomica antes do envio, por isso duas replicas nunca avisam duas vezes.
 * Quem desativou (users.notify_ready) tambem fica marcado, para o job nao ser reavaliado para sempre.
 */
@Service
class ReadyNotifier(private val jdbc: JdbcClient, private val email: EmailService) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun notifyReady(limit: Int = 20): Int {
        val rows = jdbc.sql(
            """UPDATE generation_jobs j SET ready_notified_at = now() WHERE j.id IN (
                 SELECT id FROM generation_jobs WHERE status = 'SUCCEEDED' AND ready_notified_at IS NULL AND purged_at IS NULL
                   AND updated_at > now() - interval '2 days'
                 ORDER BY updated_at LIMIT :n FOR UPDATE SKIP LOCKED)
               RETURNING (SELECT email FROM users u WHERE u.id = j.user_id AND u.deleted_at IS NULL AND u.notify_ready)""",
        ).param("n", limit).query { rs, _ -> rs.getString(1) }.list()
        var sent = 0
        for (to in rows) {
            if (to == null) continue
            try {
                email.sendVideoReady(to)
                sent++
            } catch (e: Exception) {
                log.error("event=ready_email_failed reason={}", e.message)
            }
        }
        return sent
    }
}
