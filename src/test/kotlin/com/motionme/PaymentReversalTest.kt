package com.motionme

import com.motionme.service.FulfillResult
import com.motionme.service.LedgerService
import com.motionme.service.PaymentService
import com.motionme.service.ReverseResult
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PaymentReversalTest : IntegrationTestBase() {
    @Autowired lateinit var payments: PaymentService
    @Autowired lateinit var ledger: LedgerService

    private fun paid(user: UUID): Pair<UUID, String> {
        val pkg = jdbc.sql("SELECT id FROM coin_packages WHERE code = 'STARTER'").query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        val pay = UUID.randomUUID()
        val pi = "pi_${UUID.randomUUID()}"
        jdbc.sql("INSERT INTO payments (id, user_id, package_id, coins, amount_cents, currency, withdrawal_waiver_at) VALUES (:id, :u, :p, 100, 499, 'eur', now())")
            .param("id", pay).param("u", user).param("p", pkg).update()
        assertEquals(FulfillResult.CREDITED, payments.fulfill(pay, "cs_$pay", 499, "eur", "paid", pi))
        return pay to pi
    }

    private fun row(pay: UUID) = jdbc.sql("SELECT status, clawback_coins, shortfall_coins FROM payments WHERE id = :i").param("i", pay)
        .query { rs, _ -> Triple(rs.getString(1), rs.getInt(2), rs.getInt(3)) }.single()

    @Test
    fun `full refund removes unspent coins and is idempotent`() {
        val u = newUser()
        val (pay, pi) = paid(u)
        ledger.debit(u, 30, "debit:t1:$pay")
        assertEquals(ReverseResult.DONE, payments.reverse(pi, "REFUNDED"))
        assertEquals(Triple("REFUNDED", 70, 30), row(pay)) // 30 ja gastas: perda para revisao humana
        assertEquals(0L, ledger.balance(u))
        assertEquals(ReverseResult.IGNORED, payments.reverse(pi, "REFUNDED"), "second delivery must be a no-op")
        assertEquals(0L, ledger.balance(u))
    }

    @Test
    fun `dispute removes all coins when unspent and unknown intent changes nothing`() {
        val u = newUser()
        val (pay, pi) = paid(u)
        assertEquals(ReverseResult.DONE, payments.reverse(pi, "DISPUTED"))
        assertEquals(Triple("DISPUTED", 100, 0), row(pay))
        assertEquals(0L, ledger.balance(u))
        assertEquals(ReverseResult.NOT_FOUND, payments.reverse("pi_unknown", "REFUNDED"))
    }

    @Test
    fun `expired checkout closes only a pending payment`() {
        val u = newUser()
        val pkg = jdbc.sql("SELECT id FROM coin_packages WHERE code = 'STARTER'").query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        val pend = UUID.randomUUID()
        jdbc.sql("INSERT INTO payments (id, user_id, package_id, coins, amount_cents, currency) VALUES (:id, :u, :p, 100, 499, 'eur')")
            .param("id", pend).param("u", u).param("p", pkg).update()
        payments.expire(pend)
        assertEquals("FAILED", row(pend).first)
        val (done, _) = paid(u)
        payments.expire(done)
        assertEquals("PAID", row(done).first)
    }
}
