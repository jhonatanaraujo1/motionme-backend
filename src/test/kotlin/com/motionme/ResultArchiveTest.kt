package com.motionme

import com.motionme.service.GenerationService
import com.motionme.service.JobWorker
import com.motionme.service.ResultArchiver
import com.motionme.service.ResultDownloader
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Downloader controlavel: nenhum teste toca na rede. */
class FakeResultDownloader : ResultDownloader {
    @Volatile var bytes: ByteArray = ByteArray(0)
    @Volatile var contentType = "video/mp4"
    @Volatile var fail = false
    val requested = mutableListOf<URI>()

    override fun download(uri: URI, maxBytes: Long, sink: Path): String {
        requested += uri
        if (fail) throw IOException("boom")
        if (bytes.size > maxBytes) throw IOException("too large")
        Files.write(sink, bytes)
        return contentType
    }
}

@TestConfiguration
class FakeDownloaderConfig {
    @Bean
    @Primary
    fun fakeResultDownloader() = FakeResultDownloader()
}

@Import(FakeDownloaderConfig::class)
class ResultArchiveTest : IntegrationTestBase() {
    @Autowired lateinit var archiver: ResultArchiver
    @Autowired lateinit var downloader: FakeResultDownloader
    @Autowired lateinit var storage: InMemoryObjectStorage
    @Autowired lateinit var generation: GenerationService
    @Autowired lateinit var worker: JobWorker

    private fun mp4(size: Int = 4096): ByteArray =
        ByteArray(size).also { "\u0000\u0000\u0000\u0018ftypmp42".toByteArray(Charsets.ISO_8859_1).copyInto(it) }

    @BeforeEach
    fun reset() {
        downloader.bytes = mp4()
        downloader.contentType = "video/mp4"
        downloader.fail = false
        downloader.requested.clear()
    }

    private fun succeededJob(url: String): Pair<UUID, UUID> {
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
            """INSERT INTO generation_jobs (id, user_id, job_type, status, photo_asset_id, reference_video_asset_id, coins_charged, provider, provider_job_id)
               VALUES (:id, :u, 'MOTION_TRANSFER', 'PROCESSING', :p, :v, 65, 'fake', 'x')""",
        ).param("id", job).param("u", u).param("p", photo).param("v", video).update()
        generation.markSucceeded(job, url)
        return u to job
    }

    private fun key(job: UUID): String? =
        jdbc.sql("SELECT result_key FROM generation_jobs WHERE id = :id").param("id", job)
            .query { rs, _ -> java.util.Optional.ofNullable(rs.getString(1)) }.single().orElse(null)

    @Test
    fun `result is copied to our storage and user gets our signed link`() {
        val (u, job) = succeededJob("https://v3.fal.media/files/abc/out.mp4")
        archiver.archive(job, u, "https://v3.fal.media/files/abc/out.mp4")
        val k = assertNotNull(key(job))
        assertEquals("results/$u/$job.mp4", k)
        assertEquals(4096, storage.objects[k]?.size)
        val view = generation.get(u, job)
        assertEquals("memory://$k", view.resultUrl)
    }

    @Test
    fun `hosts outside the allowlist are never fetched`() {
        for (url in listOf("https://evil.example.com/a.mp4", "https://fal.media.evil.com/a.mp4", "http://v3.fal.media/a.mp4", "https://169.254.169.254/latest")) {
            val (u, job) = succeededJob("https://v3.fal.media/ok.mp4").let { it.first to it.second }
            runCatching { archiver.archive(job, u, url) }
            assertNull(key(job), url)
        }
        assertTrue(downloader.requested.isEmpty())
    }

    @Test
    fun `non-mp4 payload is rejected and nothing is stored`() {
        downloader.bytes = ByteArray(4096) { 'A'.code.toByte() }
        val (u, job) = succeededJob("https://v3.fal.media/files/x.mp4")
        runCatching { archiver.archive(job, u, "https://v3.fal.media/files/x.mp4") }
        assertNull(key(job))
        assertTrue(storage.objects.keys.none { it.contains(job.toString()) })
    }

    @Test
    fun `download failure keeps the original link and retries up to the limit`() {
        downloader.fail = true
        val (_, job) = succeededJob("https://v3.fal.media/files/y.mp4")
        repeat(10) {
            archiver.archivePending(50)
            // a reserva (lease) protege contra repeticao imediata; simula o fim dos 10 min
            jdbc.sql("UPDATE generation_jobs SET claimed_at = NULL WHERE id = :id").param("id", job).update()
        }
        val attempts = jdbc.sql("SELECT archive_attempts FROM generation_jobs WHERE id = :id").param("id", job).query { rs, _ -> rs.getInt(1) }.single()
        assertEquals(8, attempts)
        assertNull(key(job))
        val url = jdbc.sql("SELECT result_url FROM generation_jobs WHERE id = :id").param("id", job).query { rs, _ -> rs.getString(1) }.single()
        assertEquals("https://v3.fal.media/files/y.mp4", url)
    }

    @Autowired lateinit var exports: com.motionme.service.ExportService

    @Test
    fun `export view is empty until ready, then signs our keys and is private to the owner`() {
        val (u, job) = succeededJob("https://v3.fal.media/files/e.mp4")
        assertEquals(false, exports.view(u, job).ready)
        jdbc.sql("UPDATE generation_jobs SET export_ready_at = now(), cover_count = 2 WHERE id = :id").param("id", job).update()
        val v = exports.view(u, job)
        assertTrue(v.ready)
        assertEquals("memory://results/$u/$job/master.mp4", v.masterUrl)
        assertEquals("memory://results/$u/$job/feed_4x5.mp4", v.feedUrl)
        assertEquals(2, v.coverUrls.size)
        // outro utilizador nao ve nem sabe que o job existe
        kotlin.test.assertFailsWith<com.motionme.exception.NotFoundException> { exports.view(newUser(), job) }
    }

    @Test
    fun `retention purge also removes export files`() {
        val (u, job) = succeededJob("https://v3.fal.media/files/p.mp4")
        listOf("master.mp4", "feed_4x5.mp4", "cover_1.jpg").forEach { storage.objects["results/$u/$job/$it"] = ByteArray(10) }
        jdbc.sql("UPDATE generation_jobs SET export_ready_at = now(), cover_count = 1, expires_at = now() - interval '1 minute' WHERE id = :id").param("id", job).update()
        worker.purgeExpiredResults()
        assertTrue(storage.objects.keys.none { it.startsWith("results/$u/$job/") })
        assertEquals(false, exports.view(u, job).ready)
    }

    @Test
    fun `retention purge deletes the stored object`() {
        val (u, job) = succeededJob("https://v3.fal.media/files/z.mp4")
        archiver.archive(job, u, "https://v3.fal.media/files/z.mp4")
        val k = key(job)
        jdbc.sql("UPDATE generation_jobs SET expires_at = now() - interval '1 minute' WHERE id = :id").param("id", job).update()
        worker.purgeExpiredResults()
        assertNull(storage.objects[k])
        assertNull(key(job))
    }

    @Test
    fun `a claimed job is not archived twice in the lease window`() {
        downloader.fail = true
        val (_, job) = succeededJob("https://v3.fal.media/files/z.mp4")
        archiver.archivePending(50)
        archiver.archivePending(50) // segunda replica/ciclo dentro dos 10 min: nao pega o mesmo job
        val attempts = jdbc.sql("SELECT archive_attempts FROM generation_jobs WHERE id = :id").param("id", job).query { rs, _ -> rs.getInt(1) }.single()
        assertEquals(1, attempts)
    }
}
