package com.motionme

import com.motionme.domain.AssetKind
import com.motionme.domain.JobStatus
import com.motionme.exception.BadRequestException
import com.motionme.provider.ProviderStatus
import com.motionme.service.ConsentService
import com.motionme.service.GenerationService
import com.motionme.service.LedgerIntegrityService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Previa gratis: so 1 por conta, so o modelo barato, teto diario GLOBAL (nao depende do numero de contas) e nunca toca no ledger. */
class FreePreviewTest : IntegrationTestBase() {
    @Autowired lateinit var generation: GenerationService
    @Autowired lateinit var consent: ConsentService
    @Autowired lateinit var provider: FakeVideoProvider
    @Autowired lateinit var integrity: LedgerIntegrityService

    @BeforeEach
    fun reset() {
        provider.failSubmit = false
        provider.status = ProviderStatus.Processing
        ownerJdbc.sql("DELETE FROM generation_jobs WHERE is_preview").update()
    }

    private fun swapTemplate(swap: Boolean = true): UUID {
        val id = UUID.randomUUID()
        ownerJdbc.sql(
            """INSERT INTO templates (id, slug, title, category, badge, preview_url, reference_storage_key, duration_seconds, rights_basis, active, supports_swap)
               VALUES (:id, :s, 'T', 'danca', 'TOP', 'https://cdn.example.test/p.mp4', 'templates/k.mp4', 8, 'Producao propria', true, :sw)""",
        ).param("id", id).param("s", "t-" + id.toString().take(8)).param("sw", swap).update()
        return id
    }

    private fun readyUser(email: String? = null): Pair<UUID, UUID> {
        val u = newUser()
        if (email != null) jdbc.sql("UPDATE users SET email = :e WHERE id = :id").param("e", email).param("id", u).update()
        consent.accept(u, consent.currentVersion, "127.0.0.1")
        val photo = UUID.randomUUID()
        jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, :k, :key, 'image/png', 10, :h)")
            .param("id", photo).param("u", u).param("k", AssetKind.PHOTO.name).param("key", "users/$u/$photo.bin").param("h", "0".repeat(64)).update()
        return u to photo
    }

    private fun ledgerRows(u: UUID) = jdbc.sql("SELECT count(*) FROM ledger_entries WHERE user_id = :u").param("u", u).query { rs, _ -> rs.getInt(1) }.single()

    @Test
    fun `a free preview costs the user nothing and never touches the ledger`() {
        val (u, p) = readyUser()
        val job = generation.createPreview(u, Ips.next(), p, swapTemplate())
        assertEquals(JobStatus.PROCESSING, job.status)
        assertEquals(0, job.coinsCharged)
        assertEquals(0, ledgerRows(u))
    }

    @Test
    fun `only one preview per account`() {
        val (u, p) = readyUser()
        val t = swapTemplate()
        generation.createPreview(u, Ips.next(), p, t)
        val ex = assertThrows<BadRequestException> { generation.createPreview(u, Ips.next(), p, t) }
        assertEquals("PREVIEW_ALREADY_USED", ex.code)
    }

    @Test
    fun `disposable email addresses get no preview`() {
        val (u, p) = readyUser("alguem@mailinator.com")
        val ex = assertThrows<BadRequestException> { generation.createPreview(u, Ips.next(), p, swapTemplate()) }
        assertEquals("PREVIEW_NOT_AVAILABLE", ex.code)
    }

    @Test
    fun `only swap-capable templates qualify, the cheap model`() {
        val (u, p) = readyUser()
        val ex = assertThrows<BadRequestException> { generation.createPreview(u, Ips.next(), p, swapTemplate(false)) }
        assertEquals("PREVIEW_NOT_AVAILABLE", ex.code)
    }

    @Test
    fun `the same IP cannot farm previews with several accounts`() {
        val t = swapTemplate()
        val ip = Ips.next()
        repeat(2) { val (u, p) = readyUser(); generation.createPreview(u, ip, p, t) }
        val (u3, p3) = readyUser()
        val ex = assertThrows<BadRequestException> { generation.createPreview(u3, ip, p3, t) }
        assertEquals("PREVIEW_NOT_AVAILABLE", ex.code)
    }

    @Test
    fun `the global daily cap stops previews no matter how many accounts exist`() {
        val t = swapTemplate()
        repeat(2) { val (u, p) = readyUser(); generation.createPreview(u, Ips.next(), p, t) } // 2 x 47c = 94c, teto de 100c
        val (u, p) = readyUser()
        val ex = assertThrows<BadRequestException> { generation.createPreview(u, Ips.next(), p, t) }
        assertEquals("PREVIEW_CAP_REACHED", ex.code)
        // quem foi recusado pelo teto nao gasta o seu direito: pode tentar amanha
        assertNull(jdbc.sql("SELECT preview_used_at FROM users WHERE id = :id").param("id", u)
            .query { rs, _ -> java.util.Optional.ofNullable(rs.getTimestamp(1)) }.single().orElse(null))
    }

    @Test
    fun `concurrent previews never exceed the daily cap`() {
        val t = swapTemplate()
        val users = (1..8).map { readyUser() }
        val ok = AtomicInteger()
        val go = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(8)
        users.map { (u, p) ->
            pool.submit { go.await(); runCatching { generation.createPreview(u, Ips.next(), p, t); ok.incrementAndGet() } }
        }
        go.countDown()
        pool.shutdown(); pool.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals(2, ok.get(), "teto de 100c com previas de 47c = no maximo 2")
    }

    @Test
    fun `a failed preview gives the right back and creates no refund`() {
        val (u, p) = readyUser()
        val t = swapTemplate()
        provider.failSubmit = true
        val failed = generation.createPreview(u, Ips.next(), p, t)
        assertEquals(JobStatus.FAILED, failed.status)
        assertEquals(0, ledgerRows(u))
        provider.failSubmit = false
        val retry = generation.createPreview(u, Ips.next(), p, t)
        assertEquals(JobStatus.PROCESSING, retry.status)
    }

    @Test
    fun `a failed preview is not flagged as an unrefunded job by the audit`() {
        val (u, p) = readyUser()
        provider.failSubmit = true
        val failed = generation.createPreview(u, Ips.next(), p, swapTemplate())
        ownerJdbc.sql("UPDATE generation_jobs SET updated_at = now() - interval '2 hours' WHERE id = :id").param("id", failed.id).update()
        assertTrue(integrity.violations().none { it.check == "failed_job_not_refunded" && it.detail == failed.id.toString() })
    }

    @Test
    fun `status says available only to who can actually use the preview`() {
        val (u, p) = readyUser()
        assertTrue(generation.previewAvailable(u))
        generation.createPreview(u, Ips.next(), p, swapTemplate())
        assertTrue(!generation.previewAvailable(u), "depois de usada deixa de ser oferecida")
        val (d, _) = readyUser("x@mailinator.com")
        assertTrue(!generation.previewAvailable(d))
    }
}
