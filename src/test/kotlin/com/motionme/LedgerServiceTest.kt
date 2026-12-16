package com.motionme

import com.motionme.domain.LedgerKind
import com.motionme.exception.IdempotencyConflictException
import com.motionme.exception.InsufficientCoinsException
import com.motionme.service.LedgerService
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataAccessException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LedgerServiceTest : IntegrationTestBase() {
    @Autowired lateinit var ledger: LedgerService

    @Test
    fun `credit is idempotent - same key credits once`() {
        val u = newUser()
        val first = ledger.credit(u, LedgerKind.PURCHASE, 100, "k-$u")
        val second = ledger.credit(u, LedgerKind.PURCHASE, 100, "k-$u")
        assertFalse(first.replayed)
        assertTrue(second.replayed)
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `same key with different amount is rejected`() {
        val u = newUser()
        ledger.credit(u, LedgerKind.PURCHASE, 100, "k-$u")
        assertThrows<IdempotencyConflictException> { ledger.credit(u, LedgerKind.PURCHASE, 999, "k-$u") }
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `debit beyond balance fails and leaves balance untouched`() {
        val u = newUser()
        ledger.credit(u, LedgerKind.PURCHASE, 20, "buy-$u")
        assertThrows<InsufficientCoinsException> { ledger.debit(u, 30, "spend-$u") }
        assertEquals(20, ledger.balance(u))
        assertEquals(1, ledger.history(u, 50).size)
    }

    @Test
    fun `concurrent debits never overspend`() {
        val u = newUser()
        ledger.credit(u, LedgerKind.PURCHASE, 100, "buy-$u")
        val pool = Executors.newFixedThreadPool(12)
        val start = CountDownLatch(1)
        val ok = AtomicInteger()
        val insufficient = AtomicInteger()
        repeat(12) { i ->
            pool.submit {
                start.await()
                try {
                    ledger.debit(u, 30, "spend-$u-$i")
                    ok.incrementAndGet()
                } catch (e: InsufficientCoinsException) {
                    insufficient.incrementAndGet()
                }
            }
        }
        start.countDown()
        pool.shutdown()
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS))
        assertEquals(3, ok.get())
        assertEquals(9, insufficient.get())
        assertEquals(10, ledger.balance(u))
    }

    @Test
    fun `concurrent duplicate requests with the same key debit once`() {
        val u = newUser()
        ledger.credit(u, LedgerKind.PURCHASE, 100, "buy-$u")
        val pool = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        repeat(8) {
            pool.submit { start.await(); ledger.debit(u, 30, "same-$u") }
        }
        start.countDown()
        pool.shutdown()
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS))
        assertEquals(70, ledger.balance(u))
    }

    @Test
    fun `runtime role cannot rewrite the ledger`() {
        val u = newUser()
        ledger.credit(u, LedgerKind.PURCHASE, 10, "buy-$u")
        assertThrows<DataAccessException> {
            jdbc.sql("UPDATE ledger_entries SET amount = 999 WHERE user_id = :u").param("u", u).update()
        }
        assertThrows<DataAccessException> {
            jdbc.sql("DELETE FROM ledger_entries WHERE user_id = :u").param("u", u).update()
        }
        assertEquals(10, ledger.balance(u))
    }

    @Test
    fun `unknown wallet is rejected`() {
        assertThrows<com.motionme.exception.NotFoundException> { ledger.balance(UUID.randomUUID()) }
    }
}
