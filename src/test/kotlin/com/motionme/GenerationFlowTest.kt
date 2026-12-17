package com.motionme

import com.motionme.domain.AssetKind
import com.motionme.domain.JobStatus
import com.motionme.domain.JobType
import com.motionme.domain.LedgerKind
import com.motionme.exception.ConsentRequiredException
import com.motionme.exception.InsufficientCoinsException
import com.motionme.provider.ProviderStatus
import com.motionme.service.ConsentService
import com.motionme.service.CreateJob
import com.motionme.service.GenerationService
import com.motionme.service.JobWorker
import com.motionme.service.LedgerService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import kotlin.test.assertEquals

class GenerationFlowTest : IntegrationTestBase() {
    @Autowired lateinit var generation: GenerationService
    @Autowired lateinit var ledger: LedgerService
    @Autowired lateinit var consent: ConsentService
    @Autowired lateinit var worker: JobWorker
    @Autowired lateinit var provider: FakeVideoProvider

    // O provedor falso e um singleton partilhado com o scheduler real: nao deixar Succeeded/Failed para os outros testes.
    @org.junit.jupiter.api.AfterEach
    fun restore() {
        provider.failSubmit = false
        provider.status = ProviderStatus.Processing
    }

    @BeforeEach
    fun reset() {
        provider.failSubmit = false
        provider.status = ProviderStatus.Processing
    }

    private fun asset(user: UUID, kind: AssetKind): UUID {
        val id = UUID.randomUUID()
        jdbc.sql(
            """INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256)
               VALUES (:id, :u, :k, :key, 'image/png', 10, :h)""",
        ).param("id", id).param("u", user).param("k", kind.name).param("key", "users/$user/$id.bin")
            .param("h", "0".repeat(64)).update()
        return id
    }

    private fun ready(balance: Long, accepted: Boolean = true): Triple<UUID, UUID, UUID> {
        val u = newUser()
        if (balance > 0) fund(u, balance)
        if (accepted) consent.accept(u, consent.currentVersion, "127.0.0.1")
        return Triple(u, asset(u, AssetKind.PHOTO), asset(u, AssetKind.REFERENCE_VIDEO))
    }

    @Test
    fun `successful submit charges coins once and job goes PROCESSING`() {
        val (u, photo, video) = ready(100)
        val job = generation.create(u, CreateJob(JobType.MOTION_TRANSFER, photo, video, null, null, null))
        assertEquals(JobStatus.PROCESSING, job.status)
        assertEquals(65, job.coinsCharged)
        assertEquals(35, ledger.balance(u))
    }

    @Test
    fun `scenery addon and script are priced`() {
        val (u, photo, video) = ready(100)
        val job = generation.create(u, CreateJob(JobType.MOTION_TRANSFER_SCRIPT, photo, video, null, "praia ao por do sol", "Ola, pessoal!"))
        assertEquals(90, job.coinsCharged) // 80 + 10
        assertEquals(10, ledger.balance(u))
    }

    @Test
    fun `provider failure at submit refunds automatically`() {
        val (u, photo, video) = ready(100)
        provider.failSubmit = true
        val job = generation.create(u, CreateJob(JobType.MOTION_TRANSFER, photo, video, null, null, null))
        assertEquals(JobStatus.FAILED, job.status)
        assertEquals(100, ledger.balance(u))
        val kinds = ledger.history(u, 10).map { it.kind }
        assertEquals(setOf(LedgerKind.PURCHASE, LedgerKind.DEBIT, LedgerKind.REFUND), kinds.toSet())
    }

    @Test
    fun `provider failure during processing refunds once even if worker runs twice`() {
        val (u, photo, video) = ready(100)
        val job = generation.create(u, CreateJob(JobType.MOTION_TRANSFER, photo, video, null, null, null))
        provider.status = ProviderStatus.Failed("render error")
        worker.pollProcessing()
        worker.pollProcessing()
        assertEquals(JobStatus.FAILED, generation.get(u, job.id).status)
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `provider success marks job SUCCEEDED and keeps the charge`() {
        val (u, photo, video) = ready(100)
        val job = generation.create(u, CreateJob(JobType.MOTION_TRANSFER, photo, video, null, null, null))
        provider.status = ProviderStatus.Succeeded("https://example.invalid/r.mp4")
        worker.pollProcessing()
        val done = generation.get(u, job.id)
        assertEquals(JobStatus.SUCCEEDED, done.status)
        assertEquals("https://example.invalid/r.mp4", done.resultUrl)
        assertEquals(35, ledger.balance(u))
    }

    @Test
    fun `non-https or malformed result url from the provider is rejected and refunded`() {
        for (bad in listOf("javascript:alert(1)", "http://insecure.example/x.mp4", "data:text/html;base64,AAAA", "https://ok.example/a b.mp4")) {
            val (u, photo, video) = ready(100)
            val job = generation.create(u, CreateJob(JobType.MOTION_TRANSFER, photo, video, null, null, null))
            provider.status = ProviderStatus.Succeeded(bad)
            worker.pollProcessing()
            val after = generation.get(u, job.id)
            assertEquals(JobStatus.FAILED, after.status, "url=$bad")
            assertEquals(null, after.resultUrl)
            assertEquals(100, ledger.balance(u), "coins refunded for url=$bad")
        }
    }

    @Test
    fun `orphan PENDING job is refunded by the worker after timeout`() {
        val (u, photo, video) = ready(100)
        val id = UUID.randomUUID()
        // simula crash entre debito e submit: job PENDING + debito, sem provider
        ledger.debit(u, 30, "job:$id:debit", "JOB", id.toString())
        jdbc.sql(
            """INSERT INTO generation_jobs (id, user_id, job_type, photo_asset_id, reference_video_asset_id, coins_charged, created_at, updated_at)
               VALUES (:id, :u, 'MOTION_TRANSFER', :p, :v, 30, now() - interval '1 hour', now() - interval '1 hour')""",
        ).param("id", id).param("u", u).param("p", photo).param("v", video).update()
        worker.expireStalePending()
        assertEquals(JobStatus.FAILED, generation.get(u, id).status)
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `no consent blocks generation and charges nothing`() {
        val (u, photo, video) = ready(100, accepted = false)
        assertThrows<ConsentRequiredException> {
            generation.create(u, CreateJob(JobType.MOTION_TRANSFER, photo, video, null, null, null))
        }
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `insufficient coins creates no job`() {
        val (u, photo, video) = ready(10)
        assertThrows<InsufficientCoinsException> {
            generation.create(u, CreateJob(JobType.MOTION_TRANSFER, photo, video, null, null, null))
        }
        assertEquals(10, ledger.balance(u))
        assertEquals(0, generation.list(u, 10).size)
    }

    @Test
    fun `cannot use another user's asset`() {
        val (u, _, _) = ready(100)
        val (_, otherPhoto, otherVideo) = ready(0)
        assertThrows<com.motionme.exception.NotFoundException> {
            generation.create(u, CreateJob(JobType.MOTION_TRANSFER, otherPhoto, otherVideo, null, null, null))
        }
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `polling is fair, with more jobs than one batch every job is eventually polled`() {
        val u = newUser()
        val photo = asset(u, AssetKind.PHOTO)
        val video = asset(u, AssetKind.REFERENCE_VIDEO)
        val ids = (1..130).map {
            UUID.randomUUID().also { id ->
                jdbc.sql(
                    """INSERT INTO generation_jobs (id, user_id, job_type, status, photo_asset_id, reference_video_asset_id, coins_charged, provider, provider_job_id)
                       VALUES (:id, :u, 'MOTION_TRANSFER', 'PROCESSING', :p, :v, 65, :prov, 'x')""",
                ).param("id", id).param("u", u).param("p", photo).param("v", video).param("prov", provider.name).update()
            }
        }
        worker.pollProcessing()
        val firstRound = jdbc.sql("SELECT count(*) FROM generation_jobs WHERE id = ANY(:ids) AND last_polled_at IS NOT NULL")
            .param("ids", ids.toTypedArray()).query { rs, _ -> rs.getInt(1) }.single()
        assertEquals(100, firstRound) // um lote
        worker.pollProcessing()
        val secondRound = jdbc.sql("SELECT count(*) FROM generation_jobs WHERE id = ANY(:ids) AND last_polled_at IS NOT NULL")
            .param("ids", ids.toTypedArray()).query { rs, _ -> rs.getInt(1) }.single()
        assertEquals(130, secondRound) // os 30 restantes entram logo a seguir: ninguem fica de fora
        // limpeza: 130 jobs PROCESSING a mais poluiriam o scheduler real dos outros testes
        ownerJdbc.sql("DELETE FROM generation_jobs WHERE id = ANY(:ids)").param("ids", ids.toTypedArray()).update()
    }
}
