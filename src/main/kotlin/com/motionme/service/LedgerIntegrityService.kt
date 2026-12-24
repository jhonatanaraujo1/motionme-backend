package com.motionme.service

import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service

/** Uma violacao encontrada pela reconciliacao: [check] diz qual regra, [detail] identifica o registo (ids, nunca PII). */
data class IntegrityViolation(val check: String, val detail: String)

/**
 * Auditoria continua do dinheiro. Os triggers do banco (V18) impedem estas situacoes; isto prova, de forma independente,
 * que nenhuma aconteceu (ex.: alguem com a role dona mexeu a mao) e acusa as que exigem REVISAO HUMANA.
 * Somente leitura. Nunca corrige nada sozinho: dinheiro so muda por acto humano ou pelo webhook do Stripe.
 */
@Service
class LedgerIntegrityService(private val jdbc: JdbcClient, private val alerts: OpsAlerts) {
    private val log = LoggerFactory.getLogger(javaClass)

    private val checks: List<Pair<String, String>> = listOf(
        "wallet_matches_ledger" to
            """SELECT w.user_id::text FROM wallets w
               WHERE w.balance <> COALESCE((SELECT SUM(amount) FROM ledger_entries l WHERE l.user_id = w.user_id), 0)""",
        "purchase_has_paid_payment" to
            """SELECT l.id::text FROM ledger_entries l LEFT JOIN payments p ON p.id::text = l.ref_id
               WHERE l.kind = 'PURCHASE' AND (p.id IS NULL OR p.user_id <> l.user_id OR p.coins <> l.amount
                 OR p.status NOT IN ('PAID', 'REFUNDED', 'DISPUTED'))""",
        "paid_payment_has_exactly_one_purchase" to
            """SELECT p.id::text FROM payments p
               WHERE p.status IN ('PAID', 'REFUNDED', 'DISPUTED')
                 AND (SELECT COUNT(*) FROM ledger_entries l WHERE l.kind = 'PURCHASE' AND l.ref_id = p.id::text) <> 1""",
        "unpaid_payment_has_no_coins" to
            """SELECT p.id::text FROM payments p
               WHERE p.status IN ('CREATED', 'FAILED', 'MISMATCH')
                 AND EXISTS (SELECT 1 FROM ledger_entries l WHERE l.kind = 'PURCHASE' AND l.ref_id = p.id::text)""",
        "refund_matches_failed_job" to
            """SELECT l.id::text FROM ledger_entries l LEFT JOIN generation_jobs j ON j.id::text = l.ref_id
               WHERE l.kind = 'REFUND' AND (j.id IS NULL OR j.status <> 'FAILED' OR j.coins_charged <> l.amount OR j.user_id <> l.user_id)""",
        "no_double_spend_per_job" to
            """SELECT ref_id FROM ledger_entries WHERE kind = 'DEBIT' AND ref_type = 'JOB' GROUP BY ref_id HAVING COUNT(*) > 1""",
        "no_manual_credit_outside_review" to
            """SELECT id::text FROM ledger_entries WHERE kind = 'ADJUSTMENT' AND amount > 0""",
        // Abaixo: nao e fraude, e dinheiro/cliente a precisar de um humano.
        "failed_job_not_refunded" to
            """SELECT j.id::text FROM generation_jobs j
               WHERE j.status = 'FAILED' AND NOT j.is_preview AND COALESCE(j.failure_reason, '') <> 'account_deleted'
                 AND j.updated_at < now() - interval '30 minutes'
                 AND NOT EXISTS (SELECT 1 FROM ledger_entries l WHERE l.idempotency_key = 'job:' || j.id || ':refund')""",
        // Stripe/Visa penalizam taxas de disputa acima de ~0,9-1%: alerta cedo (0,5% dos pagamentos dos ultimos 30 dias).
        "dispute_rate_above_half_percent_30d" to
            """SELECT round(100.0 * count(*) FILTER (WHERE status = 'DISPUTED') / NULLIF(count(*), 0), 2)::text || '%' FROM payments
               WHERE paid_at >= now() - interval '30 days' AND status IN ('PAID', 'REFUNDED', 'DISPUTED')
               HAVING count(*) FILTER (WHERE status = 'DISPUTED') > 0
                  AND count(*) FILTER (WHERE status = 'DISPUTED') * 200 > count(*)""",
        "payment_needs_human_review" to
            """SELECT id::text FROM payments WHERE status = 'MISMATCH' OR shortfall_coins > 0""",
    )

    fun violations(): List<IntegrityViolation> =
        checks.flatMap { (name, sql) ->
            jdbc.sql(sql).query { rs, _ -> rs.getString(1) }.list().map { IntegrityViolation(name, it) }
        }

    /** De hora a hora. Em producao, ligar um alerta a este ERROR (REVISAO HUMANA NECESSARIA). */
    @Scheduled(fixedDelay = 3_600_000, initialDelay = 300_000)
    fun audit() {
        try {
            val found = violations()
            if (found.isEmpty()) log.info("event=ledger_audit_ok") else
                found.groupBy { it.check }.forEach { (check, items) ->
                    log.error("event=ledger_audit_violation check={} count={} ids={} - REVISAO HUMANA NECESSARIA", check, items.size, items.take(10).map { it.detail })
                    alerts.raise("ledger_$check", "Problema no registo de moedas: $check (${items.size})", "A verificação das moedas encontrou ${items.size} caso(s) em $check. NÃO é normal: reveja de imediato (ids nos logs).", 720)
                }
        } catch (e: Exception) {
            log.error("event=ledger_audit_failed", e)
        }
    }
}
