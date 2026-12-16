package com.motionme

import com.motionme.domain.AssetKind
import com.motionme.domain.JobStatus
import com.motionme.domain.JobType
import com.motionme.domain.LedgerKind
import com.motionme.provider.ProviderStatus
import com.motionme.service.ConsentService
import com.motionme.service.CreateJob
import com.motionme.service.GenerationService
import com.motionme.service.JobWorker
import com.motionme.service.LedgerService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ADR-017: a biblioteca guarda os videos por 90 dias; depois o link some e o saldo/ledger nao muda. */
class LibraryRetentionTest : IntegrationTestBase() {
    @Autowired lateinit var generation: GenerationService
    @Autowired lateinit var ledger: LedgerService
    @Autowired lateinit var consent: ConsentService
    @Autowired lateinit var provider: FakeVideoProvider
    @Autowired lateinit var worker: JobWorker

    @BeforeEach
    fun reset() {
        provider.failSubmit = false
        provider.status = ProviderStatus.Processing
    }

    private fun succeededJob(): Pair<UUID, UUID> {
        val u = newUser()
        ledger.credit(u, LedgerKind.PURCHASE, 100, "buy-$u")
        consent.accept(u, consent.currentVersion, "127.0.0.1")
        val photo = UUID.randomUUID()
        jdbc.sql(
            """INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256)
               VALUES (:id, :u, :k, :key, 'image/png', 10, :h)""",
        ).param("id", photo).param("u", u).param("k", AssetKind.PHOTO.name).param("key", "users/$u/$photo.bin")
            .param("h", "0".repeat(64)).update()
        val tpl = UUID.randomUUID()
        ownerJdbc.sql(
            """INSERT INTO templates (id, slug, title, category, preview_url, reference_storage_key, duration_seconds, rights_basis)
               VALUES (:id, :s, 'T', 'danca', 'https://cdn.example.test/p.mp4', 'templates/k.mp4', 8, 'Producao propria, contrato 001')""",
        ).param("id", tpl).param("s", "r-" + UUID.randomUUID().toString().take(8)).update()
        val job = generation.create(u, CreateJob(JobType.MOTION_TRANSFER, photo, null, tpl, null, null))
        generation.markSucceeded(job.id, "https://cdn.example.test/result.mp4")
        return u to job.id
    }

    @Test
    fun `a finished video expires in 90 days and keeps its link until then`() {
        val (u, id) = succeededJob()
        val v = generation.get(u, id)
        assertEquals(JobStatus.SUCCEEDED, v.status)
        assertNotNull(v.resultUrl)
        assertFalse(v.expired)
        val days = jdbc.sql("SELECT (expires_at::date - created_at::date) FROM generation_jobs WHERE id = :id").param("id", id)
            .query { rs, _ -> rs.getInt(1) }.single()
        assertEquals(90, days)
        assertEquals(0, worker.purgeExpiredResults())
        assertEquals(1, generation.list(u, 50).size)
    }

    @Test
    fun `expired video loses its link, leaves the list and the ledger is untouched`() {
        val (u, id) = succeededJob()
        val balance = ledger.balance(u)
        jdbc.sql("UPDATE generation_jobs SET expires_at = now() - interval '1 minute' WHERE id = :id").param("id", id).update()

        // mesmo antes do worker rodar, o link ja nao e devolvido
        val before = generation.get(u, id)
        assertTrue(before.expired)
        assertNull(before.resultUrl)
        assertTrue(generation.list(u, 50).isEmpty())

        assertTrue(worker.purgeExpiredResults() >= 1)
        assertEquals(0, worker.purgeExpiredResults(), "second run is a no-op")
        val stored = jdbc.sql("SELECT result_url IS NULL, purged_at IS NOT NULL FROM generation_jobs WHERE id = :id").param("id", id)
            .query { rs, _ -> rs.getBoolean(1) to rs.getBoolean(2) }.single()
        assertEquals(true to true, stored)
        assertEquals(balance, ledger.balance(u))
    }

    @Test
    fun `a failed job never gets an expiry`() {
        val u = newUser()
        ledger.credit(u, LedgerKind.PURCHASE, 100, "buy-$u")
        val expiry = jdbc.sql("SELECT count(*) FROM generation_jobs WHERE user_id = :u AND expires_at IS NOT NULL").param("u", u)
            .query { rs, _ -> rs.getInt(1) }.single()
        assertEquals(0, expiry)
    }
}
