package com.motionme

import com.motionme.service.LedgerService
import com.motionme.service.PaymentService
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.test.assertEquals

/**
 * A conta Stripe e partilhada com outras apps (ex.: OneAppFit): cada app trata so dos seus eventos.
 * Garante que um evento de outra app nunca mexe em saldo nem em pagamentos nossos, que o ruido (503 em reembolsos de outra app)
 * desaparece, e que nada disto enfraquece o que ja funcionava (compras sem marca, reembolso de pagamento nosso, QA-19).
 */
@AutoConfigureMockMvc
class StripeOwnEventsTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: MockMvc
    @Autowired lateinit var ledger: LedgerService
    @Autowired lateinit var paymentService: PaymentService
    @Autowired lateinit var stripe: FakeStripeSessions

    private val secret = "whsec_test_only"

    private fun sign(payload: String): String {
        val t = System.currentTimeMillis() / 1000
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(secret.toByteArray(), "HmacSHA256")) }
        return "t=$t,v1=" + mac.doFinal("$t.$payload".toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun send(payload: String) =
        mvc.perform(post("/api/v1/webhooks/stripe").contentType(MediaType.APPLICATION_JSON).content(payload).header("Stripe-Signature", sign(payload)))

    private fun payment(user: UUID): UUID {
        val id = UUID.randomUUID()
        val pkg = jdbc.sql("SELECT id FROM coin_packages WHERE code = 'STARTER'").query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        jdbc.sql("INSERT INTO payments (id, user_id, package_id, coins, amount_cents, currency) VALUES (:id, :u, :p, 100, 2990, 'brl')")
            .param("id", id).param("u", user).param("p", pkg).update()
        return id
    }

    private fun paymentStatus(id: UUID) =
        jdbc.sql("SELECT status FROM payments WHERE id = :id").param("id", id).query { rs, _ -> rs.getString(1) }.single()

    private fun sessionEvent(paymentId: UUID, app: String?, pi: String? = null, type: String = "checkout.session.completed"): String {
        val meta = if (app != null) ",\"metadata\":{\"app\":\"$app\"}" else ""
        val intent = if (pi != null) ",\"payment_intent\":\"$pi\"" else ""
        return "{\"id\":\"evt_${UUID.randomUUID()}\",\"object\":\"event\",\"type\":\"$type\",\"data\":{\"object\":{" +
            "\"id\":\"cs_test_${UUID.randomUUID()}\",\"object\":\"checkout.session\",\"client_reference_id\":\"$paymentId\"," +
            "\"amount_total\":2990,\"currency\":\"brl\",\"payment_status\":\"paid\"$meta$intent}}}"
    }

    private fun refundEvent(pi: String) =
        "{\"id\":\"evt_${UUID.randomUUID()}\",\"object\":\"event\",\"type\":\"charge.refunded\",\"data\":{\"object\":{" +
            "\"id\":\"ch_${UUID.randomUUID()}\",\"object\":\"charge\",\"payment_intent\":\"$pi\",\"refunded\":true}}}"

    private fun disputeEvent(pi: String) =
        "{\"id\":\"evt_${UUID.randomUUID()}\",\"object\":\"event\",\"type\":\"charge.dispute.created\",\"data\":{\"object\":{" +
            "\"id\":\"dp_${UUID.randomUUID()}\",\"object\":\"dispute\",\"payment_intent\":\"$pi\"}}}"

    @Test
    fun `checkout marks both the session and the payment intent as motionme`() {
        val id = UUID.randomUUID()
        val params = paymentService.checkoutParams(id, "Starter", 100, 499, "eur")
        assertEquals("motionme", params.metadata["app"])
        assertEquals("motionme", params.paymentIntentData.metadata["app"])
        assertEquals(id.toString(), params.clientReferenceId)
    }

    @Test
    fun `whoever pays always comes back to the current site, not to an address left in another variable`() {
        val params = paymentService.checkoutParams(UUID.randomUUID(), "Starter", 100, 499, "eur")
        assertEquals("http://localhost:3000/?checkout=success", params.successUrl) // application-test.yml ainda diz /ok
        assertEquals("http://localhost:3000/?checkout=cancel", params.cancelUrl)
    }

    @Test
    fun `a session tagged by another app never credits, even if its id matches one of our payments`() {
        val u = newUser()
        val p = payment(u)
        send(sessionEvent(p, app = "oneappfit")).andExpect(status().isOk)
        assertEquals(0, ledger.balance(u))
        assertEquals("CREATED", paymentStatus(p))
    }

    @Test
    fun `a session from another app without a payment of ours is ignored with 200`() {
        val before = jdbc.sql("SELECT count(*) FROM payments").query { rs, _ -> rs.getLong(1) }.single()
        send(sessionEvent(UUID.randomUUID(), app = null)).andExpect(status().isOk)
        send(sessionEvent(UUID.randomUUID(), app = "oneappfit")).andExpect(status().isOk)
        assertEquals(before, jdbc.sql("SELECT count(*) FROM payments").query { rs, _ -> rs.getLong(1) }.single())
    }

    @Test
    fun `our tagged session credits, and so does an untagged one for our payment (sessions created before the tag)`() {
        val a = newUser()
        val pa = payment(a)
        send(sessionEvent(pa, app = "motionme")).andExpect(status().isOk)
        assertEquals(100, ledger.balance(a))
        val b = newUser()
        val pb = payment(b)
        send(sessionEvent(pb, app = null)).andExpect(status().isOk)
        assertEquals(100, ledger.balance(b))
    }

    @Test
    fun `an expired event only closes our payment when the session is ours`() {
        val u = newUser()
        val foreign = payment(u)
        send(sessionEvent(foreign, app = "oneappfit", type = "checkout.session.expired")).andExpect(status().isOk)
        assertEquals("CREATED", paymentStatus(foreign))
        val ours = payment(u)
        send(sessionEvent(ours, app = "motionme", type = "checkout.session.expired")).andExpect(status().isOk)
        assertEquals("FAILED", paymentStatus(ours))
    }

    @Test
    fun `a refund or dispute of another app is ignored with 200 and a refund of ours before the credit still waits for a retry`() {
        try {
            stripe.paymentIntentApps["pi_other"] = "oneappfit"
            stripe.paymentIntentApps["pi_ours"] = "motionme"
            send(refundEvent("pi_other")).andExpect(status().isOk)
            send(refundEvent("pi_without_tag")).andExpect(status().isOk) // o Stripe nao o conhece ou sem marca: nao e nosso
            send(disputeEvent("pi_other")).andExpect(status().isOk)
            send(refundEvent("pi_ours")).andExpect(status().isServiceUnavailable) // QA-19: o credito ainda vem a caminho
            send(disputeEvent("pi_ours")).andExpect(status().isServiceUnavailable)
        } finally {
            stripe.paymentIntentApps.clear()
        }
    }

    @Test
    fun `if Stripe cannot tell whose the payment intent is, the refund is retried and never ignored`() {
        try {
            stripe.failingIntentLookup = true
            send(refundEvent("pi_other")).andExpect(status().isServiceUnavailable)
            send(disputeEvent("pi_other")).andExpect(status().isServiceUnavailable)
        } finally {
            stripe.failingIntentLookup = false
        }
    }

    @Test
    fun `a refund of a payment we know still takes the coins back without asking Stripe`() {
        val u = newUser()
        val p = payment(u)
        val pi = "pi_known_${UUID.randomUUID()}"
        send(sessionEvent(p, app = "motionme", pi = pi)).andExpect(status().isOk)
        assertEquals(100, ledger.balance(u))
        try {
            stripe.failingIntentLookup = true // se perguntasse ao Stripe, daria 503: nao pergunta, o pi e conhecido
            send(refundEvent(pi)).andExpect(status().isOk)
        } finally {
            stripe.failingIntentLookup = false
        }
        assertEquals(0, ledger.balance(u))
        assertEquals("REFUNDED", paymentStatus(p))
    }
}
