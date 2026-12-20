package com.motionme

import com.motionme.media.VideoStamper
import com.motionme.service.GenerationService
import com.motionme.service.JobWorker
import com.motionme.service.ResultArchiver
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Marcador controlavel: sem ffmpeg. "Marca" = acrescenta 16 bytes, para os testes distinguirem a copia com marca da limpa. */
class FakeVideoStamper : VideoStamper {
    @Volatile var fail = false
    override fun stamp(src: Path, dst: Path) {
        if (fail) throw IOException("ffmpeg boom")
        Files.write(dst, Files.readAllBytes(src) + ByteArray(16) { 7 })
    }
}

@TestConfiguration
class FakeStamperConfig {
    @Bean
    @Primary
    fun fakeVideoStamper() = FakeVideoStamper()
}

/** A decisao da marca de agua e do job; o link limpo do provedor nunca chega ao cliente; a copia limpa e privada e apagada com o resto. */
@Import(FakeDownloaderConfig::class, FakeStamperConfig::class)
class WatermarkArchiveTest : IntegrationTestBase() {
    @Autowired lateinit var archiver: ResultArchiver
    @Autowired lateinit var downloader: FakeResultDownloader
    @Autowired lateinit var stamper: FakeVideoStamper
    @Autowired lateinit var storage: InMemoryObjectStorage
    @Autowired lateinit var generation: GenerationService
    @Autowired lateinit var worker: JobWorker

    private val url = "https://v3.fal.media/files/abc/out.mp4"

    @BeforeEach
    fun reset() {
        downloader.bytes = ByteArray(4096).also { "\u0000\u0000\u0000\u0018ftypmp42".toByteArray(Charsets.ISO_8859_1).copyInto(it) }
        downloader.fail = false
        downloader.requested.clear()
        stamper.fail = false
    }

    private fun succeededJob(watermark: Boolean): Pair<UUID, UUID> {
        val u = newUser()
        val photo = UUID.randomUUID().also { id ->
            jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, 'PHOTO', :k, 'image/png', 10, :h)")
                .param("id", id).param("u", u).param("k", "users/$u/$id.bin").param("h", "0".repeat(64)).update()
        }
        val video = UUID.randomUUID().also { id ->
            jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, 'REFERENCE_VIDEO', :k, 'video/mp4', 10, :h)")
                .param("id", id).param("u", u).param("k", "users/$u/$id.bin").param("h", "0".repeat(64)).update()
        }
        val job = UUID.randomUUID()
        jdbc.sql(
            """INSERT INTO generation_jobs (id, user_id, job_type, status, photo_asset_id, reference_video_asset_id, coins_charged, provider, provider_job_id, watermark)
               VALUES (:id, :u, 'MOTION_TRANSFER', 'PROCESSING', :p, :v, 65, 'fake', 'x', :wm)""",
        ).param("id", job).param("u", u).param("p", photo).param("v", video).param("wm", watermark).update()
        generation.markSucceeded(job, url)
        return u to job
    }

    private fun col(job: UUID, c: String): String? =
        jdbc.sql("SELECT $c FROM generation_jobs WHERE id = :id").param("id", job)
            .query { rs, _ -> java.util.Optional.ofNullable(rs.getString(1)) }.single().orElse(null)

    @Test
    fun `a watermarked job stores the stamped video as the result and the clean one privately`() {
        val (u, job) = succeededJob(watermark = true)
        archiver.archive(job, u, url, watermark = true)
        assertEquals("results/$u/$job.mp4", col(job, "result_key"))
        assertEquals("results/$u/$job.clean.mp4", col(job, "clean_key"))
        assertEquals(4096 + 16, storage.objects["results/$u/$job.mp4"]?.size, "o que o cliente recebe tem a marca")
        assertEquals(4096, storage.objects["results/$u/$job.clean.mp4"]?.size, "a copia limpa e a original do provedor")
        // O cliente so recebe a copia com marca; o link da copia limpa nunca sai por JobView.
        val view = generation.get(u, job)
        assertEquals("memory://results/$u/$job.mp4", view.resultUrl)
        assertFalse(view.finalizing)
    }

    @Test
    fun `a job without watermark is archived exactly as before`() {
        val (u, job) = succeededJob(watermark = false)
        archiver.archive(job, u, url, watermark = false)
        assertEquals(4096, storage.objects["results/$u/$job.mp4"]?.size)
        assertNull(col(job, "clean_key"))
        // O armazenamento em memoria e partilhado entre testes: so interessa o que e DESTE job.
        assertTrue(storage.objects.keys.none { it.contains(job.toString()) && it.endsWith(".clean.mp4") })
    }

    @Test
    fun `while the stamped copy is not ready the client gets no link at all, never the clean provider link`() {
        val (u, job) = succeededJob(watermark = true)
        val view = generation.get(u, job)
        assertNull(view.resultUrl, "o link do provedor e SEM marca: nao pode sair antes da copia marcada")
        assertTrue(view.finalizing)
        assertFalse(view.expired)
    }

    @Test
    fun `if stamping fails nothing is stored, the job stays finalizing and the archive retries`() {
        stamper.fail = true
        val (u, job) = succeededJob(watermark = true)
        runCatching { archiver.archive(job, u, url, watermark = true) }
        assertNull(col(job, "result_key"))
        assertNull(col(job, "clean_key"))
        assertTrue(storage.objects.keys.none { it.contains(job.toString()) }, "nao fica objeto orfao")
        assertNull(generation.get(u, job).resultUrl)
        // O proximo ciclo (marcador de novo a funcionar) conclui.
        stamper.fail = false
        archiver.archive(job, u, url, watermark = true)
        assertNotNull(col(job, "result_key"))
    }

    @Test
    fun `after the archive gives up the provider link is delivered, paying and getting nothing is worse than no watermark`() {
        stamper.fail = true
        val (u, job) = succeededJob(watermark = true)
        repeat(10) {
            archiver.archivePending(50)
            jdbc.sql("UPDATE generation_jobs SET claimed_at = NULL WHERE id = :id").param("id", job).update()
        }
        assertEquals("8", col(job, "archive_attempts"))
        val view = generation.get(u, job)
        assertFalse(view.finalizing)
        assertEquals(url, view.resultUrl)
    }

    @Test
    fun `archivePending stamps jobs flagged for watermark and leaves the others alone`() {
        val (wu, wjob) = succeededJob(watermark = true)
        val (pu, pjob) = succeededJob(watermark = false)
        archiver.archivePending(50)
        assertEquals(4096 + 16, storage.objects["results/$wu/$wjob.mp4"]?.size)
        assertEquals(4096, storage.objects["results/$pu/$pjob.mp4"]?.size)
    }

    @Test
    fun `retention purge removes the clean copy too`() {
        val (u, job) = succeededJob(watermark = true)
        archiver.archive(job, u, url, watermark = true)
        jdbc.sql("UPDATE generation_jobs SET expires_at = now() - interval '1 minute' WHERE id = :id").param("id", job).update()
        worker.purgeExpiredResults()
        assertTrue(storage.objects.keys.none { it.contains(job.toString()) }, "a copia sem marca nao pode sobreviver a retencao")
        assertNull(col(job, "clean_key"))
        assertNull(col(job, "result_key"))
    }
}
