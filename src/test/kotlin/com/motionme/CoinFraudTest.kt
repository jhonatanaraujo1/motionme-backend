package com.motionme

import com.motionme.domain.AssetKind
import com.motionme.domain.JobType
import com.motionme.domain.LedgerKind
import com.motionme.service.CreateJob
import com.motionme.service.GenerationService
import com.motionme.service.LedgerIntegrityService
import com.motionme.service.LedgerService
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.dao.DataAccessException
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Burlas de dinheiro. Cada teste e uma tentativa de ATACANTE: criar moedas sem pagar, duplica-las, apaga-las ou
 * adultera-las. Camada 1 = o proprio banco (a role de runtime e a "app comprometida"); camada 2 = webhook/servicos;
 * camada 3 = API HTTP; camada 4 = reconciliacao independente. Se um destes falhar, ha dinheiro em risco.
 */
@AutoConfigureMockMvc
class CoinFraudTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: MockMvc
    @Autowired lateinit var ledger: LedgerService
    @Autowired lateinit var generation: GenerationService
    @Autowired lateinit var consent: com.motionme.service.ConsentService
    @Autowired lateinit var integrity: LedgerIntegrityService
    @Autowired lateinit var evidence: com.motionme.service.DisputeEvidenceService
    @Autowired lateinit var provider: FakeVideoProvider

    private val secret = "whsec_test_only"

    // ---------------------------------------------------------------- helpers

    private fun refused(message: String? = null, block: () -> Unit) {
        val e = runCatching(block).exceptionOrNull()
        assertTrue(e is DataAccessException, "the database must refuse this, got: $e")
        if (message != null) {
            val msg = generateSequence(e as Throwable?) { it.cause }.mapNotNull { it.message }.joinToString(" | ")
            assertTrue(msg.contains(message, ignoreCase = true), "expected '$message' in: $msg")
        }
    }

    private fun createdPayment(user: UUID, coins: Int = 100, cents: Int = 499): UUID {
        val id = UUID.randomUUID()
        val pkg = jdbc.sql("SELECT id FROM coin_packages WHERE code = 'STARTER'").query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        jdbc.sql("INSERT INTO payments (id, user_id, package_id, coins, amount_cents, currency, withdrawal_waiver_at) VALUES (:id, :u, :p, :c, :a, 'eur', now())")
            .param("id", id).param("u", user).param("p", pkg).param("c", coins).param("a", cents).update()
        return id
    }

    private fun forgePurchase(user: UUID, coins: Long, ref: String?, key: String = "purchase:$ref", refType: String? = "PAYMENT") {
        val bal = ledger.balance(user)
        jdbc.sql(
            "INSERT INTO ledger_entries (user_id, kind, amount, balance_after, idempotency_key, ref_type, ref_id) VALUES (:u, 'PURCHASE', :a, :b, :k, :rt, :ri)",
        ).param("u", user).param("a", coins).param("b", bal + coins).param("k", key).param("rt", refType).param("ri", ref).update()
    }

    private fun sign(payload: String, secret: String = this.secret, ts: Long = System.currentTimeMillis() / 1000): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(secret.toByteArray(), "HmacSHA256")) }
        return "t=$ts,v1=" + mac.doFinal("$ts.$payload".toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun checkoutEvent(p: UUID, cents: Long, status: String = "paid", type: String = "checkout.session.completed", pi: String = "pi_$p", currency: String = "eur") = """
        {"id":"evt_${UUID.randomUUID()}","object":"event","type":"$type","data":{"object":{
          "id":"cs_test_$p","object":"checkout.session","client_reference_id":"$p","payment_intent":"$pi",
          "amount_total":$cents,"currency":"$currency","payment_status":"$status"}}}
    """.trimIndent()

    private fun send(payload: String, signature: String = sign(payload)) =
        mvc.perform(post("/api/v1/webhooks/stripe").contentType(MediaType.APPLICATION_JSON).content(payload).header("Stripe-Signature", signature))

    private fun payStatus(p: UUID) = jdbc.sql("SELECT status FROM payments WHERE id = :i").param("i", p).query { rs, _ -> rs.getString(1) }.single()

    private fun asset(user: UUID, kind: AssetKind): UUID {
        val id = UUID.randomUUID()
        jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, :k, :key, 'image/png', 10, :h)")
            .param("id", id).param("u", user).param("k", kind.name).param("key", "users/$user/$id.bin").param("h", "0".repeat(64)).update()
        return id
    }

    /** Utilizador com 100 moedas legitimas e um job em curso (65 moedas cobradas). */
    private fun userWithJob(): Pair<UUID, UUID> {
        val u = newUser()
        provider.failSubmit = false
        fund(u, 100)
        consent.accept(u, consent.currentVersion, "127.0.0.1")
        val job = generation.create(u, CreateJob(JobType.MOTION_TRANSFER, asset(u, AssetKind.PHOTO), asset(u, AssetKind.REFERENCE_VIDEO), null, null, null))
        return u to job.id
    }

    // ---------------------------------------------------- 1. banco: criar moedas sem pagar

    @Test
    fun `cannot mint coins without a payment`() {
        val u = newUser()
        refused("PURCHASE without a matching PAID payment") { forgePurchase(u, 1_000_000, ref = null, key = "x-$u", refType = null) }
        refused("PURCHASE without a matching PAID payment") { forgePurchase(u, 1_000_000, ref = UUID.randomUUID().toString()) }
        assertEquals(0, ledger.balance(u))
    }

    @Test
    fun `cannot mint coins against an unpaid payment`() {
        val u = newUser()
        val created = createdPayment(u)
        refused("PURCHASE without a matching PAID payment") { forgePurchase(u, 100, created.toString()) }
        assertEquals(0, ledger.balance(u))
    }

    @Test
    fun `cannot spend someone else's payment`() {
        val victim = newUser()
        val thief = newUser()
        val victimPayment = paidPayment(victim)
        refused("PURCHASE without a matching PAID payment") { forgePurchase(thief, 100, victimPayment.toString()) }
        assertEquals(0, ledger.balance(thief))
    }

    @Test
    fun `cannot credit more coins than the payment bought`() {
        val u = newUser()
        val pay = paidPayment(u, coins = 100)
        refused("PURCHASE without a matching PAID payment") { forgePurchase(u, 100_000, pay.toString()) }
        assertEquals(0, ledger.balance(u))
    }

    @Test
    fun `one payment credits once even under another idempotency key`() {
        val u = newUser()
        val pay = fund(u, 100)
        refused { forgePurchase(u, 100, pay.toString(), key = "another-key-${UUID.randomUUID()}") }
        refused { forgePurchase(u, 100, pay.toString()) } // mesma chave canonica: unique
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `application cannot grant manual positive adjustments`() {
        val u = newUser()
        assertThrows<IllegalArgumentException> { ledger.credit(u, LedgerKind.ADJUSTMENT, 500, "adj-$u") }
        refused("ADJUSTMENT not allowed") {
            jdbc.sql("INSERT INTO ledger_entries (user_id, kind, amount, balance_after, idempotency_key) VALUES (:u, 'ADJUSTMENT', 500, 500, :k)")
                .param("u", u).param("k", "adj-raw-$u").update()
        }
        assertEquals(0, ledger.balance(u))
    }

    @Test
    fun `application cannot take coins away outside a confirmed reversal`() {
        val u = newUser()
        val pay = fund(u, 100)
        refused("ADJUSTMENT not allowed") {
            jdbc.sql("INSERT INTO ledger_entries (user_id, kind, amount, balance_after, idempotency_key, ref_type, ref_id) VALUES (:u, 'ADJUSTMENT', -100, 0, :k, 'PAYMENT', :r)")
                .param("u", u).param("k", "reversal:$pay").param("r", pay.toString()).update()
        }
        assertEquals(100, ledger.balance(u))
    }

    // ---------------------------------------------------- 2. banco: a carteira nao se edita a mao

    @Test
    fun `wallet balance cannot be edited directly`() {
        val u = newUser()
        fund(u, 100)
        refused("does not match ledger") { jdbc.sql("UPDATE wallets SET balance = 999999 WHERE user_id = :u").param("u", u).update() }
        refused("does not match ledger") { jdbc.sql("UPDATE wallets SET balance = 0 WHERE user_id = :u").param("u", u).update() }
        refused("does not match ledger") { jdbc.sql("UPDATE wallets SET balance = balance + 1").update() }
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `wallet cannot be created pre-funded, moved to another user or deleted`() {
        val rich = UUID.randomUUID()
        jdbc.sql("INSERT INTO users (id, email, password_hash) VALUES (:id, :e, 'x')").param("id", rich).param("e", "$rich@test.local").update()
        refused("does not match ledger") { jdbc.sql("INSERT INTO wallets (user_id, balance) VALUES (:u, 5000)").param("u", rich).update() }

        val a = newUser(); val b = newUser()
        fund(a, 100)
        refused { jdbc.sql("UPDATE wallets SET user_id = :b WHERE user_id = :a").param("a", a).param("b", b).update() }
        refused("permission denied") { jdbc.sql("DELETE FROM wallets WHERE user_id = :u").param("u", a).update() }
        assertEquals(100, ledger.balance(a))
    }

    @Test
    fun `ledger entry must be consistent with the wallet it changes`() {
        val u = newUser()
        fund(u, 100)
        refused("inconsistent") {
            jdbc.sql("INSERT INTO ledger_entries (user_id, kind, amount, balance_after, idempotency_key) VALUES (:u, 'DEBIT', -10, 999, :k)")
                .param("u", u).param("k", "lie-$u").update()
        }
        assertEquals(100, ledger.balance(u))
    }

    // ---------------------------------------------------- 3. banco: pagamentos congelados, estados so para a frente

    @Test
    fun `a payment is born CREATED and its terms are frozen`() {
        val u = newUser()
        val pkg = jdbc.sql("SELECT id FROM coin_packages WHERE code = 'STARTER'").query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        refused("born CREATED") {
            jdbc.sql("INSERT INTO payments (user_id, package_id, coins, amount_cents, currency, status, paid_at) VALUES (:u, :p, 100, 499, 'eur', 'PAID', now())")
                .param("u", u).param("p", pkg).update()
        }
        val p = createdPayment(u)
        refused("frozen") { jdbc.sql("UPDATE payments SET coins = 1000000 WHERE id = :i").param("i", p).update() }
        refused("frozen") { jdbc.sql("UPDATE payments SET amount_cents = 1 WHERE id = :i").param("i", p).update() }
        refused("frozen") { jdbc.sql("UPDATE payments SET user_id = :o WHERE id = :i").param("o", newUser()).param("i", p).update() }
        refused("PAID requires paid_at") { jdbc.sql("UPDATE payments SET status = 'PAID' WHERE id = :i").param("i", p).update() }
    }

    @Test
    fun `payment states only move forward`() {
        val u = newUser()
        val paid = paidPayment(u)
        refused("illegal payment transition") { jdbc.sql("UPDATE payments SET status = 'CREATED' WHERE id = :i").param("i", paid).update() }
        refused("illegal payment transition") { jdbc.sql("UPDATE payments SET status = 'FAILED' WHERE id = :i").param("i", paid).update() }

        for (dead in listOf("REFUNDED", "DISPUTED")) {
            val p = paidPayment(u)
            jdbc.sql("UPDATE payments SET status = '$dead', reversed_at = now() WHERE id = :i").param("i", p).update()
            refused("illegal payment transition") { jdbc.sql("UPDATE payments SET status = 'PAID', paid_at = now() WHERE id = :i").param("i", p).update() }
        }
        for (terminal in listOf("FAILED", "MISMATCH")) {
            val p = createdPayment(u)
            jdbc.sql("UPDATE payments SET status = '$terminal' WHERE id = :i").param("i", p).update()
            refused("illegal payment transition") { jdbc.sql("UPDATE payments SET status = 'PAID', paid_at = now() WHERE id = :i").param("i", p).update() }
        }
    }

    @Test
    fun `stripe identifiers of a payment cannot be swapped`() {
        val u = newUser()
        val p = createdPayment(u)
        jdbc.sql("UPDATE payments SET stripe_session_id = 'cs_real', stripe_payment_intent_id = 'pi_real' WHERE id = :i").param("i", p).update()
        refused("immutable") { jdbc.sql("UPDATE payments SET stripe_session_id = 'cs_other' WHERE id = :i").param("i", p).update() }
        refused("immutable") { jdbc.sql("UPDATE payments SET stripe_payment_intent_id = 'pi_other' WHERE id = :i").param("i", p).update() }
    }

    // ---------------------------------------------------- 4. banco: estornos e jobs

    @Test
    fun `cannot invent a refund`() {
        val (u, job) = userWithJob() // 100 - 65 = 35
        // job ainda em curso (nao FAILED): nao ha direito a estorno
        refused("REFUND without a matching FAILED job") { forgeRefund(u, job, 65) }
        // job inexistente
        refused("REFUND without a matching FAILED job") { forgeRefund(u, UUID.randomUUID(), 65) }
        assertEquals(35, ledger.balance(u))
    }

    private fun forgeRefund(user: UUID, job: UUID, amount: Long, key: String = "job:$job:refund") {
        val bal = ledger.balance(user)
        jdbc.sql("INSERT INTO ledger_entries (user_id, kind, amount, balance_after, idempotency_key, ref_type, ref_id) VALUES (:u, 'REFUND', :a, :b, :k, 'JOB', :r)")
            .param("u", user).param("a", amount).param("b", bal + amount).param("k", key).param("r", job.toString()).update()
    }

    @Test
    fun `a refund is exactly what was charged, to the right user, once`() {
        val (u, job) = userWithJob()
        val other = newUser()
        generation.failAndRefund(job, "provider error")
        assertEquals(100, ledger.balance(u))

        refused { forgeRefund(u, job, 65) }                    // segundo estorno: chave unica
        refused { forgeRefund(u, job, 65, key = "x-$job") }   // outra chave: trigger
        refused("REFUND without a matching FAILED job") { forgeRefund(other, job, 65) } // estorno do job de outro
        assertEquals(100, ledger.balance(u))
        assertEquals(0, ledger.balance(other))
    }

    @Test
    fun `refund is bigger than the charge is refused`() {
        val (u, job) = userWithJob()
        jdbc.sql("UPDATE generation_jobs SET status = 'FAILED' WHERE id = :i").param("i", job).update()
        refused("REFUND without a matching FAILED job") { forgeRefund(u, job, 6500) }
        assertEquals(35, ledger.balance(u))
    }

    @Test
    fun `charged coins of a job cannot be rewritten and final states are final`() {
        val (_, job) = userWithJob()
        refused("immutable") { jdbc.sql("UPDATE generation_jobs SET coins_charged = 1 WHERE id = :i").param("i", job).update() }
        refused("immutable") { jdbc.sql("UPDATE generation_jobs SET user_id = :o WHERE id = :i").param("o", newUser()).param("i", job).update() }

        jdbc.sql("UPDATE generation_jobs SET status = 'SUCCEEDED' WHERE id = :i").param("i", job).update()
        refused("final state") { jdbc.sql("UPDATE generation_jobs SET status = 'FAILED' WHERE id = :i").param("i", job).update() }
    }

    @Test
    fun `a delivered video can never be refunded`() {
        val (u, job) = userWithJob()
        jdbc.sql("UPDATE generation_jobs SET status = 'SUCCEEDED' WHERE id = :i").param("i", job).update()
        generation.failAndRefund(job, "late failure signal") // ignorado: ja entregue
        refused("REFUND without a matching FAILED job") { forgeRefund(u, job, 65) }
        assertEquals(35, ledger.balance(u))
    }

    @Test
    fun `concurrent refunds of the same job pay back exactly once`() {
        val (u, job) = userWithJob()
        val pool = Executors.newFixedThreadPool(10)
        val start = CountDownLatch(1)
        repeat(10) { pool.submit { start.await(); generation.failAndRefund(job, "boom") } }
        start.countDown(); pool.shutdown()
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS))
        assertEquals(100, ledger.balance(u))
        assertEquals(1, ledger.history(u, 50).count { it.kind == LedgerKind.REFUND })
    }

    // ---------------------------------------------------- 5. webhook: duplicar / reenviar / falsificar

    @Test
    fun `the same paid event delivered concurrently credits once`() {
        val u = newUser()
        val p = createdPayment(u)
        val payload = checkoutEvent(p, 499)
        val sig = sign(payload)
        val pool = Executors.newFixedThreadPool(10)
        val start = CountDownLatch(1)
        val errors = AtomicInteger()
        val statuses = java.util.concurrent.CopyOnWriteArrayList<Int>()
        repeat(10) { pool.submit { start.await(); runCatching { statuses += send(payload, sig).andReturn().response.status }.onFailure { errors.incrementAndGet(); statuses += -1 } } }
        start.countDown(); pool.shutdown()
        assertTrue(pool.awaitTermination(60, TimeUnit.SECONDS))
        assertEquals(0, errors.get())
        assertEquals(100, ledger.balance(u), "statuses=$statuses")
        assertEquals(1, ledger.history(u, 50).count { it.kind == LedgerKind.PURCHASE })
        assertEquals("PAID", payStatus(p))
    }

    @Test
    fun `forged, stale or tampered webhooks credit nothing`() {
        val u = newUser()
        val p = createdPayment(u)
        val payload = checkoutEvent(p, 499)
        send(payload, sign(payload, secret = "whsec_attacker")).andExpect(status().isBadRequest)
        send(payload, sign(payload, ts = System.currentTimeMillis() / 1000 - 3600)).andExpect(status().isBadRequest) // replay antigo
        send(payload, sign(checkoutEvent(p, 1))).andExpect(status().isBadRequest)                                  // assinatura de outro corpo
        send(payload, "").andExpect(status().isBadRequest)
        send(payload, "t=1,v1=00").andExpect(status().isBadRequest)
        assertEquals(0, ledger.balance(u))
        assertEquals("CREATED", payStatus(p))
    }

    @Test
    fun `oversized webhook body is refused before any work`() {
        val big = "x".repeat(300 * 1024)
        mvc.perform(post("/api/v1/webhooks/stripe").contentType(MediaType.APPLICATION_JSON).content(big).header("Stripe-Signature", "t=1,v1=00"))
            .andExpect(status().isPayloadTooLarge)
    }

    @Test
    fun `event for an unknown or malformed payment reference credits nothing`() {
        val u = newUser()
        send(checkoutEvent(UUID.randomUUID(), 499)).andExpect(status().isOk)
        val bad = checkoutEvent(UUID.randomUUID(), 499).replace(Regex("\"client_reference_id\":\"[^\"]+\""), "\"client_reference_id\":\"' OR 1=1 --\"")
        send(bad).andExpect(status().isOk)
        assertEquals(0, ledger.balance(u))
    }

    @Test
    fun `wrong currency or amount never credits and the payment stays closed for good`() {
        val u = newUser()
        val p = createdPayment(u)
        send(checkoutEvent(p, 499, currency = "usd")).andExpect(status().isOk)
        assertEquals(0, ledger.balance(u))
        assertEquals("MISMATCH", payStatus(p))
        // um reenvio "correto" nao reabre o pagamento: so um humano decide
        send(checkoutEvent(p, 499)).andExpect(status().isOk)
        assertEquals(0, ledger.balance(u))
        assertEquals("MISMATCH", payStatus(p))
    }

    @Test
    fun `an expired checkout cannot be resurrected by a later paid event`() {
        val u = newUser()
        val p = createdPayment(u)
        send(checkoutEvent(p, 499, status = "unpaid", type = "checkout.session.expired")).andExpect(status().isOk)
        assertEquals("FAILED", payStatus(p))
        send(checkoutEvent(p, 499)).andExpect(status().isOk)
        assertEquals(0, ledger.balance(u))
        assertEquals("FAILED", payStatus(p))
    }

    @Test
    fun `an expired event never touches a paid payment`() {
        val u = newUser()
        val p = createdPayment(u)
        send(checkoutEvent(p, 499)).andExpect(status().isOk)
        send(checkoutEvent(p, 499, status = "unpaid", type = "checkout.session.expired")).andExpect(status().isOk)
        assertEquals("PAID", payStatus(p))
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `refunded payment cannot be re-credited by a redelivered completion`() {
        val u = newUser()
        val p = createdPayment(u)
        send(checkoutEvent(p, 499, pi = "pi_$p")).andExpect(status().isOk)
        assertEquals(100, ledger.balance(u))
        val refund = """{"id":"evt_r","object":"event","type":"charge.refunded","data":{"object":{"id":"ch_1","object":"charge","payment_intent":"pi_$p","refunded":true}}}"""
        send(refund).andExpect(status().isOk)
        assertEquals(0, ledger.balance(u))
        send(checkoutEvent(p, 499, pi = "pi_$p")).andExpect(status().isOk)
        send(refund).andExpect(status().isOk)
        assertEquals(0, ledger.balance(u))
        assertEquals("REFUNDED", payStatus(p))
    }

    @Test
    fun `partial refund does not move coins by itself`() {
        val u = newUser()
        val p = createdPayment(u)
        send(checkoutEvent(p, 499, pi = "pi_$p")).andExpect(status().isOk)
        val partial = """{"id":"evt_p","object":"event","type":"charge.refunded","data":{"object":{"id":"ch_2","object":"charge","payment_intent":"pi_$p","refunded":false}}}"""
        send(partial).andExpect(status().isOk)
        assertEquals(100, ledger.balance(u))
        assertEquals("PAID", payStatus(p))
    }

    @Test
    fun `chargeback after spending blocks the account and never makes the balance negative`() {
        val (u, _) = userWithJob() // gastou 65 de 100
        val pay = jdbc.sql("SELECT id FROM payments WHERE user_id = :u").param("u", u).query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        jdbc.sql("UPDATE payments SET stripe_payment_intent_id = 'pi_cb_$pay' WHERE id = :i").param("i", pay).update()
        val dispute = """{"id":"evt_d","object":"event","type":"charge.dispute.created","data":{"object":{"id":"dp_1","object":"dispute","payment_intent":"pi_cb_$pay"}}}"""
        send(dispute).andExpect(status().isOk)
        assertEquals(0, ledger.balance(u))
        val (shortfall, blocked) = jdbc.sql("SELECT p.shortfall_coins, (u.blocked_at IS NOT NULL) FROM payments p JOIN users u ON u.id = p.user_id WHERE p.id = :i")
            .param("i", pay).query { rs, _ -> rs.getInt(1) to rs.getBoolean(2) }.single()
        assertEquals(65, shortfall)
        assertTrue(blocked, "a chargeback with spent coins must block the account for human review")
        assertTrue(integrity.violations().any { it.check == "payment_needs_human_review" && it.detail == pay.toString() })
        assertTrue(integrity.violations().any { it.check == "dispute_rate_above_half_percent_30d" }, "dispute rate alert expected")
        val dossier = evidence.build(pay)
        assertTrue(dossier.contains("payment=$pay") && dossier.contains("withdrawal_waiver_accepted_at=") && dossier.contains("jobs_after_purchase="), dossier)
        assertFalse(dossier.contains("@test.local"), "the dossier must not carry the e-mail")
    }

    // ---------------------------------------------------- 6. API HTTP: nao ha porta para mexer no saldo

    @Test
    fun `no http route lets a user change their balance`() {
        val email = "fraud-${UUID.randomUUID()}@test.local"
        val jwt = mvc.registerVerifyLogin(mailbox, email)
        val uid = jdbc.sql("SELECT id FROM users WHERE lower(email) = lower(:e)").param("e", email).query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        val auth = "Bearer $jwt"
        val body = """{"coins":999999,"amount":999999,"balance":999999,"userId":"$uid","kind":"PURCHASE","status":"PAID"}"""
        val paths = listOf(
            "/api/v1/wallet", "/api/v1/wallet/credit", "/api/v1/wallet/ledger", "/api/v1/wallet/topup", "/api/v1/coins", "/api/v1/credits",
            "/api/v1/payments", "/api/v1/payments/credit", "/api/v1/payments/confirm", "/api/v1/payments/fulfill", "/api/v1/admin/credit", "/api/v1/admin/wallet",
            "/api/v1/webhooks", "/api/v1/internal/credit",
        )
        for (path in paths) {
            for (req in listOf(post(path), put(path), delete(path), org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(path))) {
                val code = mvc.perform(req.header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().response.status
                assertTrue(code in setOf(401, 403, 404, 405, 415), "$path must not accept writes (got $code)")
            }
        }
        assertEquals(0, ledger.balance(uid))
        mvc.perform(get("/api/v1/wallet").header("Authorization", auth)).andExpect(status().isOk)
    }

    @Test
    fun `checkout ignores client supplied price and coins and demands the withdrawal waiver`() {
        val email = "co-${UUID.randomUUID()}@test.local"
        val jwt = mvc.registerVerifyLogin(mailbox, email)
        val uid = jdbc.sql("SELECT id FROM users WHERE lower(email) = lower(:e)").param("e", email).query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        val auth = "Bearer $jwt"
        fun checkout(json: String) = mvc.perform(post("/api/v1/payments/checkout").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON).content(json))

        checkout("""{"packageCode":"STARTER"}""").andExpect(status().isBadRequest)                                   // sem renuncia
        checkout("""{"packageCode":"NAO_EXISTE","withdrawalWaiver":true}""").andExpect(status().isNotFound)
        checkout("""{"packageCode":"STARTER'; DROP TABLE payments;--","withdrawalWaiver":true}""").andExpect(status().is4xxClientError)
        // campos extra (preco/moedas/moeda) sao RECUSADOS por completo: nem sequer cria pagamento
        checkout("""{"packageCode":"STARTER","withdrawalWaiver":true,"coins":999999,"priceCents":1,"amountCents":1,"currency":"usd"}""").andExpect(status().isBadRequest)
        assertEquals(0, jdbc.sql("SELECT count(*) FROM payments WHERE user_id = :u").param("u", uid).query { rs, _ -> rs.getInt(1) }.single())
        // pedido legitimo: a linha congelada vem SEMPRE do catalogo (o Stripe de teste nao existe: falha, mas a linha fica certa)
        checkout("""{"packageCode":"STARTER","withdrawalWaiver":true}""").andReturn()
        val rows = jdbc.sql("SELECT p.coins, p.amount_cents, p.currency, c.coins, c.price_cents, c.currency FROM payments p JOIN coin_packages c ON c.id = p.package_id WHERE p.user_id = :u")
            .param("u", uid).query { rs, _ -> listOf(rs.getInt(1), rs.getInt(2), rs.getString(3).trim(), rs.getInt(4), rs.getInt(5), rs.getString(6).trim()) }.list()
        assertEquals(1, rows.size)
        rows.forEach { assertEquals(listOf(it[3], it[4], it[5]), listOf(it[0], it[1], it[2]), "checkout must freeze the catalog price") }
        assertEquals(0, ledger.balance(uid), "opening a checkout never gives coins")
    }

    @Test
    fun `blocked accounts cannot buy`() {
        val email = "blk-${UUID.randomUUID()}@test.local"
        val jwt = mvc.registerVerifyLogin(mailbox, email)
        jdbc.sql("UPDATE users SET blocked_at = now() WHERE lower(email) = lower(:e)").param("e", email).update()
        mvc.perform(post("/api/v1/payments/checkout").header("Authorization", "Bearer $jwt").contentType(MediaType.APPLICATION_JSON)
            .content("""{"packageCode":"STARTER","withdrawalWaiver":true}""")).andExpect(status().is4xxClientError)
    }

    // ---------------------------------------------------- 7. concorrencia de saldo (gastar mais do que tem)

    @Test
    fun `parallel generations cannot spend more than the balance`() {
        val u = newUser()
        fund(u, 100)
        consent.accept(u, consent.currentVersion, "127.0.0.1")
        val photo = asset(u, AssetKind.PHOTO)
        val video = asset(u, AssetKind.REFERENCE_VIDEO)
        provider.failSubmit = false
        val pool = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        val ok = AtomicInteger()
        repeat(8) {
            pool.submit {
                start.await()
                runCatching { generation.create(u, CreateJob(JobType.MOTION_TRANSFER, photo, video, null, null, null)) }.onSuccess { ok.incrementAndGet() }
            }
        }
        start.countDown(); pool.shutdown()
        assertTrue(pool.awaitTermination(60, TimeUnit.SECONDS))
        assertEquals(1, ok.get(), "100 coins buy exactly one 65-coin job")
        assertEquals(35, ledger.balance(u))
        assertEquals(1, jdbc.sql("SELECT count(*) FROM generation_jobs WHERE user_id = :u").param("u", u).query { rs, _ -> rs.getInt(1) }.single())
    }

    // ---------------------------------------------------- 8. reconciliacao independente

    @Test
    fun `reconciliation finds no fraud in the accounts exercised here and flags what needs a human`() {
        val u = newUser()
        val pay = fund(u, 100)
        val (u2, job2) = userWithJob()
        generation.failAndRefund(job2, "boom")
        val ids = buildSet {
            add(u.toString()); add(u2.toString()); add(pay.toString()); add(job2.toString())
            listOf(u, u2).forEach { uid ->
                jdbc.sql("SELECT id::text FROM ledger_entries WHERE user_id = :u").param("u", uid).query { rs, _ -> rs.getString(1) }.list().forEach(::add)
                jdbc.sql("SELECT id::text FROM payments WHERE user_id = :u").param("u", uid).query { rs, _ -> rs.getString(1) }.list().forEach(::add)
            }
        }
        val mine = integrity.violations().filter { it.detail in ids }
        assertTrue(mine.isEmpty(), "unexpected violations: $mine")

        // um pagamento marcado MISMATCH tem de aparecer para revisao humana
        val m = createdPayment(newUser())
        send(checkoutEvent(m, 1)).andExpect(status().isOk)
        assertTrue(integrity.violations().any { it.check == "payment_needs_human_review" && it.detail == m.toString() })
        assertFalse(integrity.violations().any { it.check == "wallet_matches_ledger" && it.detail in ids })
    }

    @Test
    fun `reconciliation detects a paid but never credited payment`() {
        val u = newUser()
        val pay = paidPayment(u) // pago e nunca creditado = cliente lesado
        assertTrue(integrity.violations().any { it.check == "paid_payment_has_exactly_one_purchase" && it.detail == pay.toString() })
    }
}
