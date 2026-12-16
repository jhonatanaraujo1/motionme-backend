package com.motionme

import com.motionme.service.LedgerService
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

@AutoConfigureMockMvc
class StripeWebhookTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: MockMvc
    @Autowired lateinit var ledger: LedgerService

    private val secret = "whsec_test_only"

    private fun sign(payload: String): String {
        val t = System.currentTimeMillis() / 1000
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(secret.toByteArray(), "HmacSHA256")) }
        val sig = mac.doFinal("$t.$payload".toByteArray()).joinToString("") { "%02x".format(it) }
        return "t=$t,v1=$sig"
    }

    private fun payment(user: UUID, coins: Int = 100, cents: Int = 2990): UUID {
        val id = UUID.randomUUID()
        val pkg = jdbc.sql("SELECT id FROM coin_packages WHERE code = 'STARTER'").query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        jdbc.sql("INSERT INTO payments (id, user_id, package_id, coins, amount_cents, currency) VALUES (:id, :u, :p, :c, :a, 'brl')")
            .param("id", id).param("u", user).param("p", pkg).param("c", coins).param("a", cents).update()
        return id
    }

    private fun event(paymentId: UUID, amount: Long, status: String = "paid", type: String = "checkout.session.completed") = """
        {"id":"evt_${UUID.randomUUID()}","object":"event","type":"$type","data":{"object":{
          "id":"cs_test_${UUID.randomUUID()}","object":"checkout.session","client_reference_id":"$paymentId",
          "amount_total":$amount,"currency":"brl","payment_status":"$status"}}}
    """.trimIndent()

    private fun send(payload: String, signature: String? = sign(payload)) =
        mvc.perform(
            post("/api/v1/webhooks/stripe").contentType(MediaType.APPLICATION_JSON).content(payload)
                .apply { if (signature != null) header("Stripe-Signature", signature) },
        )

    @Test
    fun `invalid signature is rejected and credits nothing`() {
        val u = newUser()
        val p = payment(u)
        send(event(p, 2990), "t=1,v1=deadbeef").andExpect(status().isBadRequest)
        send(event(p, 2990), null).andExpect(status().isBadRequest)
        assertEquals(0, ledger.balance(u))
    }

    @Test
    fun `paid event credits coins exactly once even when delivered twice`() {
        val u = newUser()
        val p = payment(u)
        val payload = event(p, 2990)
        send(payload).andExpect(status().isOk)
        send(payload).andExpect(status().isOk)
        send(event(p, 2990, type = "checkout.session.async_payment_succeeded")).andExpect(status().isOk)
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `unpaid session credits nothing until payment completes`() {
        val u = newUser()
        val p = payment(u)
        send(event(p, 2990, status = "unpaid")).andExpect(status().isOk)
        assertEquals(0, ledger.balance(u))
        send(event(p, 2990, type = "checkout.session.async_payment_succeeded")).andExpect(status().isOk)
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `amount mismatch credits nothing and flags payment for human review`() {
        val u = newUser()
        val p = payment(u)
        send(event(p, 1)).andExpect(status().isOk)
        assertEquals(0, ledger.balance(u))
        val status = jdbc.sql("SELECT status FROM payments WHERE id = :id").param("id", p).query { rs, _ -> rs.getString(1) }.single()
        assertEquals("MISMATCH", status)
    }

    @Test
    fun `payload cannot inflate coins - credit uses our frozen record`() {
        val u = newUser()
        val p = payment(u, coins = 100, cents = 2990)
        val payload = event(p, 2990).replace("\"payment_status\"", "\"metadata\":{\"coins\":\"999999\"},\"payment_status\"")
        send(payload).andExpect(status().isOk)
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `session id that differs from the registered one is flagged and credits nothing`() {
        val u = newUser()
        val p = payment(u)
        jdbc.sql("UPDATE payments SET stripe_session_id = 'cs_registered' WHERE id = :id").param("id", p).update()
        send(event(p, 2990)).andExpect(status().isOk) // evento traz outro cs_test_...
        assertEquals(0, ledger.balance(u))
        val st = jdbc.sql("SELECT status FROM payments WHERE id = :id").param("id", p).query { rs, _ -> rs.getString(1) }.single()
        assertEquals("MISMATCH", st)
    }
}
