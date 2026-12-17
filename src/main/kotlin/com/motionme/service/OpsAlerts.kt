package com.motionme.service

import com.motionme.config.AppProperties
import com.motionme.email.EmailService
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service

/**
 * Alertas operacionais para o fundador. Nunca levam dados pessoais (so contagens e ids de sistema).
 * Dedup com cooldown atomico em Postgres: varias replicas nao mandam o mesmo alerta, e um problema persistente
 * nao enche a caixa de correio. Sem ALERT_EMAIL configurado, fica so no log (ERROR).
 */
@Service
class OpsAlerts(private val jdbc: JdbcClient, private val email: EmailService, private val props: AppProperties) {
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
        val to = props.ops.alertEmail.trim()
        if (to.isNotEmpty()) email.sendOpsAlert(to, "[${props.brandName}] $subject", body)
        return true
    }
}
