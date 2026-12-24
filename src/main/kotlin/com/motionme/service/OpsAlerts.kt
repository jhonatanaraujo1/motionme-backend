package com.motionme.service

import com.motionme.config.AppProperties
import com.motionme.email.EmailService
import com.motionme.ops.TelegramNotifier
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service

/**
 * Alertas operacionais para o fundador. Nunca levam dados pessoais (so contagens e ids de sistema).
 * Dedup com cooldown atomico em Postgres: varias replicas nao mandam o mesmo alerta, e um problema persistente
 * nao enche a caixa de correio. Ficam sempre no historico do Ops e no log (ERROR); email e Telegram so se configurados.
 */
@Service
class OpsAlerts(
    private val jdbc: JdbcClient,
    private val email: EmailService,
    private val telegram: TelegramNotifier,
    private val props: AppProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    /** Devolve true se o alerta foi emitido agora (false = dentro do cooldown). */
    fun raise(key: String, subject: String, body: String, cooldownMinutes: Long = 180): Boolean {
        val fresh = jdbc.sql(
            """INSERT INTO ops_alerts (alert_key, last_sent_at) VALUES (:k, now())
               ON CONFLICT (alert_key) DO UPDATE SET last_sent_at = now()
                 WHERE ops_alerts.last_sent_at < now() - make_interval(mins => :m)
               RETURNING 1""",
        ).param("k", key.take(80)).param("m", cooldownMinutes.toInt()).query { rs, _ -> rs.getInt(1) }.optional().isPresent
        if (!fresh) return false
        log.error("event=ops_alert key={} subject={} - REVISAO HUMANA NECESSARIA", key, subject)
        record(key, subject, body)
        telegram.send("[${props.brandName}] $subject\n$body")
        val to = props.ops.alertEmail.trim()
        if (to.isNotEmpty()) email.sendOpsAlert(to, "[${props.brandName}] $subject", body)
        return true
    }

    /** O historico e para consultar depois: se falhar, o alerta segue na mesma pelos outros canais. */
    private fun record(key: String, subject: String, body: String) {
        try {
            jdbc.sql("INSERT INTO ops_alert_events (alert_key, subject, body) VALUES (:k, :s, :b)")
                .param("k", key.take(80)).param("s", subject.take(200)).param("b", body.take(1000)).update()
        } catch (e: Exception) {
            log.warn("event=ops_alert_history_failed key={} reason={}", key, e.javaClass.simpleName)
        }
    }
}
