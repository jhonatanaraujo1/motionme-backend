package com.motionme.service

import com.motionme.config.AppProperties
import com.motionme.domain.LedgerKind
import com.motionme.email.EmailService
import com.motionme.exception.BadRequestException
import com.motionme.exception.ExternalServiceException
import com.motionme.exception.NotFoundException
import com.stripe.exception.InvalidRequestException
import com.stripe.exception.StripeException
import com.stripe.model.checkout.Session
import com.stripe.net.RequestOptions
import com.stripe.param.checkout.SessionCreateParams
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.util.UUID

data class CoinPackage(val code: String, val name: String, val coins: Int, val priceCents: Int, val currency: String)

/** Linha do historico de compras do proprio utilizador (recibo). Nunca expoe ids do Stripe. */
data class PaymentView(
    val id: UUID, val packageName: String, val coins: Int, val amountCents: Int, val currency: String,
    val status: String, val createdAt: java.time.Instant, val paidAt: java.time.Instant?, val withdrawalWaiverAt: java.time.Instant?,
)

/** Primeira versao da API do Stripe com `branding_settings` no Checkout. */
internal const val BRANDING_API_VERSION = "2025-09-30.clover"

enum class FulfillResult { CREDITED, ALREADY_PAID, NOT_PAID_YET, UNKNOWN_PAYMENT, MISMATCH }

/** DONE = reversao aplicada; IGNORED = ja revertido/nunca creditado; NOT_FOUND = pagamento ainda desconhecido (reenvio do Stripe pode resolver). */
enum class ReverseResult { DONE, IGNORED, NOT_FOUND }

@Service
class PaymentService(
    private val jdbc: JdbcClient,
    private val ledger: LedgerService,
    private val props: AppProperties,
    private val email: EmailService,
    private val guard: AccountGuard,
    private val evidence: DisputeEvidenceService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    /** Historico do utilizador: SEMPRE filtrado por user_id (isolamento). Mais recentes primeiro, limite 1..100. */
    fun history(userId: UUID, limit: Int): List<PaymentView> =
        jdbc.sql(
            """SELECT p.id, c.name, p.coins, p.amount_cents, p.currency, p.status, p.created_at, p.paid_at, p.withdrawal_waiver_at
               FROM payments p JOIN coin_packages c ON c.id = p.package_id
               WHERE p.user_id = :u ORDER BY p.created_at DESC LIMIT :l""",
        ).param("u", userId).param("l", limit.coerceIn(1, 100)).query { rs, _ ->
            PaymentView(
                rs.getObject(1, UUID::class.java), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getString(5).trim().uppercase(), rs.getString(6),
                rs.getTimestamp(7).toInstant(), rs.getTimestamp(8)?.toInstant(), rs.getTimestamp(9)?.toInstant(),
            )
        }.list()

    fun packages(): List<CoinPackage> =
        jdbc.sql("SELECT code, name, coins, price_cents, currency FROM coin_packages WHERE active ORDER BY price_cents")
            .query { rs, _ -> CoinPackage(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getString(5)) }.list()

    /** Cria o registro de pagamento (valores congelados) e a sessao de Checkout. Retorna a URL do Stripe. */
    fun createCheckout(userId: UUID, packageCode: String, withdrawalWaiver: Boolean): String {
        // Consumidor na UE: sem renuncia expressa ao direito de livre resolucao nao ha entrega imediata de moedas.
        guard.requireNotBlocked(userId)
        if (!withdrawalWaiver) throw BadRequestException("Withdrawal waiver must be accepted to purchase digital content", "WITHDRAWAL_WAIVER_REQUIRED")
        val pkg = jdbc.sql("SELECT id, name, coins, price_cents, currency FROM coin_packages WHERE code = :c AND active")
            .param("c", packageCode)
            .query { rs, _ ->
                arrayOf<Any>(rs.getObject(1, UUID::class.java), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getString(5))
            }.optional().orElseThrow { NotFoundException("Package not found") }
        val packageId = pkg[0] as UUID
        val name = pkg[1] as String
        val coins = pkg[2] as Int
        val priceCents = pkg[3] as Int
        val currency = pkg[4] as String

        val paymentId = UUID.randomUUID()
        jdbc.sql(
            """INSERT INTO payments (id, user_id, package_id, coins, amount_cents, currency, withdrawal_waiver_at)
               VALUES (:id, :u, :p, :c, :a, :cur, now())""",
        ).param("id", paymentId).param("u", userId).param("p", packageId).param("c", coins)
            .param("a", priceCents).param("cur", currency).update()

        return try {
            val session = openSession(paymentId) { brand -> checkoutParams(paymentId, name, coins, priceCents, currency, brand) }
            jdbc.sql("UPDATE payments SET stripe_session_id = :s WHERE id = :id")
                .param("s", session.id).param("id", paymentId).update()
            session.url
        } catch (e: StripeException) {
            log.error("Stripe checkout creation failed for payment {}: {}", paymentId, e.message)
            jdbc.sql("UPDATE payments SET status = 'FAILED' WHERE id = :id").param("id", paymentId).update()
            throw ExternalServiceException("Payment provider unavailable")
        }
    }

    /**
     * Abre a sessao com o nome desta app no topo da pagina (a conta Stripe e partilhada e mostraria o nome dela).
     * O nome e um extra: se o Stripe recusar o pedido, repete sem ele e a compra segue. Outros erros sobem tal como estao.
     */
    private fun openSession(paymentId: UUID, params: (brand: String?) -> SessionCreateParams): Session {
        fun options(key: String) = RequestOptions.builder().setApiKey(props.stripe.secretKey).setIdempotencyKey(key)
        val brand = props.brandName.filterNot { it.isISOControl() }.trim()
        if (brand.isNotEmpty()) {
            try {
                // `branding_settings` so existe a partir desta versao da API; a biblioteca fixa uma anterior. Vale so para este pedido.
                val branded = RequestOptions.RequestOptionsBuilder
                    .unsafeSetStripeVersionOverride(options("checkout-$paymentId"), BRANDING_API_VERSION).build()
                return Session.create(params(brand), branded)
            } catch (e: InvalidRequestException) {
                log.warn("event=checkout_brand_refused payment={} code={} param={}: a repetir sem o nome da app", paymentId, e.code, e.param)
            }
        }
        // Chave diferente: a mesma chave com outros parametros seria recusada pelo Stripe.
        return Session.create(params(null), options("checkout-$paymentId-plain").build())
    }

    /** Parametros do Checkout. Separado de createCheckout para se poder testar (marca da app, valores) sem chamar o Stripe. */
    internal fun checkoutParams(paymentId: UUID, name: String, coins: Int, priceCents: Int, currency: String, brand: String? = null): SessionCreateParams {
        return SessionCreateParams.builder()
            .apply { if (brand != null) putExtraParam("branding_settings", mapOf("display_name" to brand)) }
            .setMode(SessionCreateParams.Mode.PAYMENT)
            // Metodos (cartao, MB WAY, Multibanco) vem do Dashboard do Stripe: ativar la. Multibanco e assincrono,
            // o credito so ocorre em checkout.session.async_payment_succeeded (ja tratado).
            .setLocale(SessionCreateParams.Locale.PT)
            // 3D Secure sempre que o banco o suporte: se a disputa for por fraude, a responsabilidade passa para o banco emissor.
            .setPaymentMethodOptions(
                SessionCreateParams.PaymentMethodOptions.builder().setCard(
                    SessionCreateParams.PaymentMethodOptions.Card.builder()
                        .setRequestThreeDSecure(SessionCreateParams.PaymentMethodOptions.Card.RequestThreeDSecure.ANY).build(),
                ).build(),
            )
            .setSuccessUrl(props.checkoutSuccessUrl)
            .setCancelUrl(props.checkoutCancelUrl)
            .setClientReferenceId(paymentId.toString())
            // Conta Stripe partilhada com outras apps: marca a sessao E o payment_intent (reembolsos/disputas trazem so o pi).
            .putMetadata(StripeOrigin.KEY, StripeOrigin.VALUE)
            .setPaymentIntentData(SessionCreateParams.PaymentIntentData.builder().putMetadata(StripeOrigin.KEY, StripeOrigin.VALUE).build())
            .addLineItem(
                SessionCreateParams.LineItem.builder()
                    .setQuantity(1L)
                    .setPriceData(
                        SessionCreateParams.LineItem.PriceData.builder()
                            .setCurrency(currency)
                            .setUnitAmount(priceCents.toLong())
                            .setProductData(
                                SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                    .setName("$coins moedas - $name").build(),
                            ).build(),
                    ).build(),
            ).build()
    }

    /**
     * Libera as moedas de um pagamento confirmado. Idempotente: webhooks duplicados/reentregues nao
     * creditam duas vezes. Moedas e valor vem da NOSSA linha em payments, nunca do payload.
     * Divergencia de valor/moeda => status MISMATCH, nada creditado, requer revisao humana.
     */
    @Transactional
    fun fulfill(
        paymentId: UUID, stripeSessionId: String?, amountTotal: Long?, currency: String?, paymentStatus: String?,
        paymentIntentId: String? = null,
    ): FulfillResult {
        if (paymentStatus != "paid") return FulfillResult.NOT_PAID_YET

        val row = jdbc.sql("SELECT user_id, coins, amount_cents, currency, status, stripe_session_id FROM payments WHERE id = :id FOR UPDATE")
            .param("id", paymentId)
            .query { rs, _ ->
                arrayOf<Any>(rs.getObject(1, UUID::class.java), rs.getInt(2), rs.getInt(3), rs.getString(4).trim(), rs.getString(5))
            }.optional().orElse(null) ?: return FulfillResult.UNKNOWN_PAYMENT

        val userId = row[0] as UUID
        val coins = row[1] as Int
        val amountCents = row[2] as Int
        val expectedCurrency = row[3] as String
        val status = row[4] as String
        val knownSession = jdbc.sql("SELECT stripe_session_id FROM payments WHERE id = :id").param("id", paymentId)
            .query { rs, _ -> rs.getString(1) }.optional().orElse(null)

        // SEC-06: um evento reenviado NUNCA reabre um pagamento ja revertido (REFUNDED/DISPUTED) nem o volta a PAID.
        if (status == "PAID" || status == "REFUNDED" || status == "DISPUTED") return FulfillResult.ALREADY_PAID
        // MISMATCH/FAILED sao estados terminais (o banco tambem os impede de voltar a PAID): so um humano os resolve.
        if (status == "MISMATCH" || status == "FAILED") {
            log.error("Payment {} arrived paid but is {} - REVISAO HUMANA NECESSARIA", paymentId, status)
            return FulfillResult.MISMATCH
        }

        if (knownSession != null && stripeSessionId != null && knownSession != stripeSessionId) {
            log.error("Payment {} MISMATCH: session {} does not match registered {}", paymentId, stripeSessionId, knownSession)
            jdbc.sql("UPDATE payments SET status = 'MISMATCH' WHERE id = :id").param("id", paymentId).update()
            return FulfillResult.MISMATCH
        }

        if (amountTotal != amountCents.toLong() || !expectedCurrency.equals(currency, ignoreCase = true)) {
            log.error("Payment {} MISMATCH: expected {} {} got {} {}", paymentId, amountCents, expectedCurrency, amountTotal, currency)
            jdbc.sql("UPDATE payments SET status = 'MISMATCH' WHERE id = :id").param("id", paymentId).update()
            return FulfillResult.MISMATCH
        }

        // Ordem importa: o banco so aceita o credito PURCHASE se o pagamento ja estiver PAID (mesma transacao).
        jdbc.sql(
            """UPDATE payments SET status = 'PAID', paid_at = now(), stripe_session_id = COALESCE(stripe_session_id, :s),
                 stripe_payment_intent_id = COALESCE(stripe_payment_intent_id, :pi) WHERE id = :id""",
        )
            .param("s", stripeSessionId).param("pi", paymentIntentId).param("id", paymentId).update()
        ledger.credit(userId, LedgerKind.PURCHASE, coins.toLong(), "purchase:$paymentId", "PAYMENT", paymentId.toString())
        sendPurchaseConfirmationAfterCommit(userId, paymentId, coins, amountCents, expectedCurrency)
        return FulfillResult.CREDITED
    }

    /**
     * Reembolso total ou disputa: marca o pagamento e retira as moedas ainda nao gastas. Idempotente.
     * Moedas ja gastas ficam em `shortfall_coins` e vao para REVISAO HUMANA (o app nunca cobra nem estorna dinheiro).
     */
    @Transactional
    fun reverse(paymentIntentId: String, newStatus: String): ReverseResult {
        require(newStatus == "REFUNDED" || newStatus == "DISPUTED") { "invalid reversal status" }
        val row = jdbc.sql("SELECT id, user_id, coins, status FROM payments WHERE stripe_payment_intent_id = :pi FOR UPDATE")
            .param("pi", paymentIntentId).query { rs, _ ->
                arrayOf<Any>(rs.getObject(1, UUID::class.java), rs.getObject(2, UUID::class.java), rs.getInt(3), rs.getString(4))
            }.optional().orElse(null)
        if (row == null) {
            // QA-19: pode ser um reembolso que chegou antes do credito; o controller responde 503 e o Stripe reenvia.
            log.warn("Reversal for payment_intent {} not in our payments (other app, or refund before the credit) - origin is checked next", paymentIntentId)
            return ReverseResult.NOT_FOUND
        }
        if (row[3] != "PAID") return ReverseResult.IGNORED // ja revertido (idempotente) ou nunca creditado
        val paymentId = row[0] as UUID
        val coins = row[2] as Int
        // Ordem importa: o banco so aceita o ADJUSTMENT negativo se o pagamento ja estiver REFUNDED/DISPUTED.
        jdbc.sql("UPDATE payments SET status = :s, reversed_at = now() WHERE id = :id").param("s", newStatus).param("id", paymentId).update()
        val taken = ledger.clawback(row[1] as UUID, coins.toLong(), "reversal:$paymentId", "PAYMENT", paymentId.toString())
        jdbc.sql("UPDATE payments SET clawback_coins = :t, shortfall_coins = :f WHERE id = :id")
            .param("t", taken.toInt()).param("f", (coins - taken).toInt()).param("id", paymentId).update()
        if (newStatus == "DISPUTED") log.warn("event=dispute_evidence {} - CONTESTAR NO STRIPE (acto humano, prazo curto)", evidence.build(paymentId))
        if (taken < coins) guard.block(row[1] as UUID) // SEC-07: moedas ja gastas num pagamento revertido: bloqueia compras/geracoes ate revisao humana
        if (taken < coins) log.error("Payment {} {}: {} coins already spent - REVISAO HUMANA NECESSARIA", paymentId, newStatus, coins - taken)
        return ReverseResult.DONE
    }

    /** Existe um pagamento nosso com este id? Eventos do Stripe sem a marca da app so contam se o pagamento for nosso. */
    fun exists(paymentId: UUID): Boolean =
        jdbc.sql("SELECT EXISTS(SELECT 1 FROM payments WHERE id = :id)").param("id", paymentId).query { rs, _ -> rs.getBoolean(1) }.single()

    /** Sessao de checkout expirada sem pagamento: fecha o registo (so se ainda CREATED). */
    @Transactional
    fun expire(paymentId: UUID) {
        jdbc.sql("UPDATE payments SET status = 'FAILED' WHERE id = :id AND status = 'CREATED'").param("id", paymentId).update()
    }

    /** Suporte duradouro exigido para a renuncia aos 14 dias (DL 24/2014): email so apos o commit, para nunca confirmar um credito revertido. */
    private fun sendPurchaseConfirmationAfterCommit(userId: UUID, paymentId: UUID, coins: Int, amountCents: Int, currency: String) {
        val send = {
            try {
                val to = jdbc.sql("SELECT email FROM users WHERE id = :u").param("u", userId).query { rs, _ -> rs.getString(1) }.optional().orElse(null)
                val waiverAt = jdbc.sql("SELECT withdrawal_waiver_at FROM payments WHERE id = :id").param("id", paymentId)
                    .query { rs, _ -> rs.getTimestamp(1)?.toInstant() }.optional().orElse(null)
                if (to != null) email.sendPurchaseConfirmation(to, paymentId, coins, amountCents, currency, waiverAt)
            } catch (e: Exception) {
                log.error("Could not queue purchase confirmation for payment {}: {}", paymentId, e.message)
            }
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
                override fun afterCommit() = send()
            })
        } else {
            send()
        }
    }
}
