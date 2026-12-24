package com.motionme.service

import com.motionme.config.AppProperties
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.util.UUID

/**
 * Rede de seguranca do webhook: se o Stripe cobrou e o aviso nao chegou (webhook por registar, secret errado, deploy a meio),
 * as moedas nao podem ficar presas. De 5 em 5 minutos pergunta AO STRIPE (com a nossa chave) pelos pagamentos que continuam
 * CREATED ha mais de 3 minutos. Se a sessao esta paga, credita pelo MESMO caminho do webhook (PaymentService.fulfill: valor,
 * moeda e sessao conferidos com a nossa linha, idempotente, FOR UPDATE). Se expirou sem pagamento, fecha o registo.
 * Nunca credita com base num pedido recebido: a fonte da verdade e a API do Stripe.
 */
@Service
class PaymentReconciler(
    private val jdbc: JdbcClient,
    private val payments: PaymentService,
    private val sessions: StripeSessions,
    private val alerts: OpsAlerts,
    private val props: AppProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private companion object {
        const val BATCH = 50
    }

    @Scheduled(fixedDelay = 300_000, initialDelay = 90_000)
    fun run() {
        try { reconcile() } catch (e: Exception) { log.error("event=payment_reconcile_failed", e) }
    }

    /** Devolve quantos pagamentos creditou (para testes). Mais recentes primeiro: um surto de abandonos nao esconde um pagamento novo. */
    fun reconcile(): Int {
        if (props.stripe.secretKey.isBlank()) return 0
        val open = jdbc.sql(
            """SELECT id, stripe_session_id FROM payments
               WHERE status = 'CREATED' AND stripe_session_id IS NOT NULL
                 AND created_at < now() - interval '3 minutes' AND created_at > now() - interval '10 days'
               ORDER BY created_at DESC LIMIT :n""",
        ).param("n", BATCH).query { rs, _ -> rs.getObject(1, UUID::class.java) to rs.getString(2) }.list()

        var credited = 0
        for ((paymentId, sessionId) in open) {
            val info = try {
                sessions.retrieve(sessionId)
            } catch (e: Exception) {
                log.warn("event=payment_reconcile_lookup_failed payment={} reason={}", paymentId, e.javaClass.simpleName)
                continue
            } ?: continue

            if (info.clientReferenceId != paymentId.toString()) {
                log.error("event=payment_reconcile_mismatch payment={} session={} - REVISAO HUMANA NECESSARIA", paymentId, sessionId)
                continue
            }
            if (info.paymentStatus == "paid") {
                val result = payments.fulfill(paymentId, info.id, info.amountTotal, info.currency, info.paymentStatus, info.paymentIntent)
                log.warn("event=payment_reconciled payment={} result={} (o webhook do Stripe nao entregou este pagamento)", paymentId, result)
                if (result == FulfillResult.CREDITED) {
                    credited++
                    alerts.raise(
                        "payment_webhook_missed", "Pagamento creditado sem webhook do Stripe",
                        "Um pagamento pago no Stripe só foi creditado pelo recuperador (o webhook não chegou). Confirme no Stripe: Developers > Webhooks, " +
                            "o endereço do MotionMe e o segredo STRIPE_WEBHOOK_SECRET no Railway.",
                        720,
                    )
                }
            } else if (info.status == "expired") {
                payments.expire(paymentId)
            }
        }
        return credited
    }
}
