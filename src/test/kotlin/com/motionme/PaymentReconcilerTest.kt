package com.motionme

import com.motionme.service.LedgerService
import com.motionme.service.PaymentReconciler
import com.motionme.service.StripeSessionInfo
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import kotlin.test.assertEquals

/** O Stripe cobrou mas o webhook nunca chegou: o recuperador pergunta ao Stripe e credita uma so vez, pelo mesmo caminho do webhook. */
class PaymentReconcilerTest : IntegrationTestBase() {
    @Autowired lateinit var reconciler: PaymentReconciler
    @Autowired lateinit var stripe: FakeStripeSessions
    @Autowired lateinit var ledger: LedgerService

    private fun payment(user: UUID, ageMinutes: Int = 30, cents: Int = 499, coins: Int = 100): Pair<UUID, String> {
        val id = UUID.randomUUID()
        val session = "cs_live_${UUID.randomUUID()}"
        val pkg = jdbc.sql("SELECT id FROM coin_packages WHERE code = 'STARTER'").query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        jdbc.sql(
            """INSERT INTO payments (id, user_id, package_id, coins, amount_cents, currency, stripe_session_id, created_at)
               VALUES (:id, :u, :p, :c, :a, 'eur', :s, now() - make_interval(mins => :m))""",
        ).param("id", id).param("u", user).param("p", pkg).param("c", coins).param("a", cents).param("s", session).param("m", ageMinutes).update()
        return id to session
    }

    private fun session(id: UUID, sessionId: String, paymentStatus: String = "paid", status: String = "complete", cents: Long = 499, ref: String = id.toString()) =
        StripeSessionInfo(sessionId, ref, status, paymentStatus, cents, "eur", "pi_${UUID.randomUUID()}")

    private fun status(id: UUID) = jdbc.sql("SELECT status FROM payments WHERE id = :id").param("id", id).query { rs, _ -> rs.getString(1) }.single()

    @Test
    fun `a paid session whose webhook never arrived is credited exactly once`() {
        val u = newUser()
        val (p, s) = payment(u)
        stripe.sessions[s] = session(p, s)
        reconciler.reconcile()
        reconciler.reconcile()
        assertEquals(100, ledger.balance(u))
        assertEquals("PAID", status(p))
    }

    @Test
    fun `an unpaid open session credits nothing and stays open`() {
        val u = newUser()
        val (p, s) = payment(u)
        stripe.sessions[s] = session(p, s, paymentStatus = "unpaid", status = "open")
        reconciler.reconcile()
        assertEquals(0, ledger.balance(u))
        assertEquals("CREATED", status(p))
    }

    @Test
    fun `an expired session closes the payment without touching the balance`() {
        val u = newUser()
        val (p, s) = payment(u)
        stripe.sessions[s] = session(p, s, paymentStatus = "unpaid", status = "expired")
        reconciler.reconcile()
        assertEquals(0, ledger.balance(u))
        assertEquals("FAILED", status(p))
    }

    @Test
    fun `a paid session with a different amount is not credited and needs human review`() {
        val u = newUser()
        val (p, s) = payment(u)
        stripe.sessions[s] = session(p, s, cents = 1)
        reconciler.reconcile()
        assertEquals(0, ledger.balance(u))
        assertEquals("MISMATCH", status(p))
    }

    @Test
    fun `a session that points to another payment is never credited`() {
        val u = newUser()
        val (p, s) = payment(u)
        stripe.sessions[s] = session(p, s, ref = UUID.randomUUID().toString())
        reconciler.reconcile()
        assertEquals(0, ledger.balance(u))
        assertEquals("CREATED", status(p))
    }

    @Test
    fun `payments younger than three minutes are left to the webhook`() {
        val u = newUser()
        val (p, s) = payment(u, ageMinutes = 0)
        stripe.sessions[s] = session(p, s)
        reconciler.reconcile()
        assertEquals(0, ledger.balance(u))
        assertEquals("CREATED", status(p))
    }

    @Test
    fun `a Stripe outage on one payment does not stop the others`() {
        val broken = newUser()
        val ok = newUser()
        val (pb, sb) = payment(broken)
        val (po, so) = payment(ok)
        stripe.failingSessionIds = setOf(sb)
        stripe.sessions[sb] = session(pb, sb)
        stripe.sessions[so] = session(po, so)
        try {
            reconciler.reconcile()
        } finally {
            stripe.failingSessionIds = emptySet()
        }
        assertEquals(0, ledger.balance(broken))
        assertEquals(100, ledger.balance(ok))
    }
}
