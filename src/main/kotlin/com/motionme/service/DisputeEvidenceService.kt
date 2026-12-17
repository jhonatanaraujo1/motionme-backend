package com.motionme.service

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import java.util.UUID

/**
 * Dossie de prova para CONTESTAR um chargeback no Stripe ("o cliente comprou, aceitou a renuncia aos 14 dias, recebeu e usou").
 * So le dados que ja guardamos; contem ids e datas, nunca email/nome/IP em claro. O envio da contestacao ao Stripe e um acto
 * HUMANO (prazo tipico: 7-21 dias): isto so prepara o material e fica no log no momento da disputa.
 */
@Service
class DisputeEvidenceService(private val jdbc: JdbcClient) {

    fun build(paymentId: UUID): String {
        val pay = jdbc.sql(
            """SELECT p.user_id, p.coins, p.amount_cents, p.currency, p.created_at, p.paid_at, p.withdrawal_waiver_at,
                      u.created_at, u.email_verified_at
               FROM payments p JOIN users u ON u.id = p.user_id WHERE p.id = :id""",
        ).param("id", paymentId).query { rs, _ ->
            mapOf(
                "user" to rs.getObject(1, UUID::class.java), "coins" to rs.getInt(2), "amount_cents" to rs.getInt(3),
                "currency" to rs.getString(4).trim(), "checkout_created" to rs.getTimestamp(5), "paid_at" to rs.getTimestamp(6),
                "withdrawal_waiver_at" to rs.getTimestamp(7), "account_created" to rs.getTimestamp(8), "email_verified_at" to rs.getTimestamp(9),
            )
        }.optional().orElse(null) ?: return "payment $paymentId not found"
        val user = pay["user"] as UUID

        val consents = jdbc.sql("SELECT version, accepted_at FROM consents WHERE user_id = :u ORDER BY accepted_at")
            .param("u", user).query { rs, _ -> "${rs.getString(1)}@${rs.getTimestamp(2).toInstant()}" }.list()
        val jobs = jdbc.sql(
            """SELECT count(*), count(*) FILTER (WHERE status = 'SUCCEEDED'), COALESCE(sum(coins_charged) FILTER (WHERE status = 'SUCCEEDED'), 0),
                      min(created_at) FILTER (WHERE status = 'SUCCEEDED'), max(created_at) FILTER (WHERE status = 'SUCCEEDED')
               FROM generation_jobs WHERE user_id = :u AND created_at >= (SELECT paid_at FROM payments WHERE id = :p)""",
        ).param("u", user).param("p", paymentId).query { rs, _ ->
            "jobs_after_purchase=${rs.getInt(1)} delivered=${rs.getInt(2)} coins_consumed_by_delivered=${rs.getLong(3)} " +
                "first_delivery=${rs.getTimestamp(4)?.toInstant()} last_delivery=${rs.getTimestamp(5)?.toInstant()}"
        }.single()
        val confirmationEmail = "purchase confirmation e-mail with the withdrawal waiver is sent after commit (EmailService.sendPurchaseConfirmation)"

        return "payment=$paymentId user=$user amount=${pay["amount_cents"]}${pay["currency"]} coins=${pay["coins"]} " +
            "checkout_created=${(pay["checkout_created"] as java.sql.Timestamp?)?.toInstant()} paid_at=${(pay["paid_at"] as java.sql.Timestamp?)?.toInstant()} " +
            "withdrawal_waiver_accepted_at=${(pay["withdrawal_waiver_at"] as java.sql.Timestamp?)?.toInstant()} " +
            "account_created=${(pay["account_created"] as java.sql.Timestamp?)?.toInstant()} email_verified_at=${(pay["email_verified_at"] as java.sql.Timestamp?)?.toInstant()} " +
            "consents=$consents $jobs; $confirmationEmail"
    }
}
