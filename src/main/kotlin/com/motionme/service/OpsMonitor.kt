package com.motionme.service

import com.motionme.config.AppProperties
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service

/** Vigia a saude do negocio (nao so do processo): jobs presos, falhas, gasto no provedor, filas e disputas. So le. */
@Service
class OpsMonitor(private val jdbc: JdbcClient, private val alerts: OpsAlerts, private val props: AppProperties) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelay = 300_000, initialDelay = 120_000)
    fun run() {
        try { check() } catch (e: Exception) { log.error("event=ops_monitor_failed", e) }
    }

    /** Devolve as chaves de alerta emitidas (para testes). */
    fun check(): List<String> {
        val raised = ArrayList<String>()
        fun raise(key: String, subject: String, body: String, cooldown: Long = 180) { if (alerts.raise(key, subject, body, cooldown)) raised += key }

        val stuck = jdbc.sql("SELECT count(*) FROM generation_jobs WHERE status = 'PROCESSING' AND updated_at < now() - interval '20 minutes'")
            .query { rs, _ -> rs.getInt(1) }.single()
        if (stuck > 0) raise("jobs_stuck", "$stuck vídeo(s) a processar há mais de 20 min",
            "Há $stuck vídeos em processamento há mais de 20 minutos. Verifique o estado do fornecedor. Ao fim de 30 min são estornados automaticamente.")

        val (failed, total) = jdbc.sql(
            """SELECT count(*) FILTER (WHERE status = 'FAILED' AND coalesce(failure_reason, '') <> 'account_deleted'), count(*)
               FROM generation_jobs WHERE status IN ('SUCCEEDED', 'FAILED') AND updated_at > now() - interval '1 hour'""",
        ).query { rs, _ -> rs.getInt(1) to rs.getInt(2) }.single()
        if (total >= 5 && failed * 5 > total) raise("failure_rate", "Taxa de falhas alta: $failed de $total na última hora",
            "Mais de 20% dos vídeos falharam na última hora ($failed/$total). Possível problema no fornecedor. Os utilizadores foram estornados.")

        val spend = jdbc.sql(
            """SELECT coalesce(sum(p.est_provider_cost_cents), 0) FROM generation_jobs j JOIN job_prices p ON p.job_type = ${PersonPickPrice.SQL_LINE_OF_JOB}
               WHERE j.created_at >= date_trunc('day', now()) AND j.status <> 'FAILED'""",
        ).query { rs, _ -> rs.getLong(1) }.single()
        if (spend > props.ops.dailySpendAlertCents) raise("daily_spend", "Gasto estimado em vídeos hoje: %d,%02d EUR".format(spend / 100, spend % 100),
            "O custo estimado dos vídeos de hoje passou o limite de alerta (%d EUR). Confirme no painel do fal.ai.".format(props.ops.dailySpendAlertCents / 100), 360)

        val backlog = jdbc.sql(
            """SELECT count(*) FROM generation_jobs WHERE status = 'SUCCEEDED' AND result_key IS NULL AND result_url IS NOT NULL
               AND purged_at IS NULL AND archive_attempts < :max AND updated_at < now() - interval '15 minutes'""",
        ).param("max", props.library.maxArchiveAttempts).query { rs, _ -> rs.getInt(1) }.single()
        if (backlog > 5) raise("archive_backlog", "$backlog vídeos por copiar para o nosso armazenamento",
            "A cópia dos resultados está atrasada ($backlog vídeos há mais de 15 min). Verifique o armazenamento e o fal.media.")

        val disputes = jdbc.sql("SELECT count(*) FROM payments WHERE status = 'DISPUTED'").query { rs, _ -> rs.getInt(1) }.single()
        if (disputes > 0) raise("disputes_$disputes", "Disputas de pagamento: $disputes no total",
            "Existem $disputes pagamentos em disputa (chargeback). Responda no painel do Stripe dentro do prazo; o dossiê foi registado nos logs.", 60 * 24 * 30)
        return raised
    }
}
