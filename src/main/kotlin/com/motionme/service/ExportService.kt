package com.motionme.service

import com.motionme.exception.NotFoundException
import com.motionme.media.VideoExporter
import com.motionme.storage.ObjectStorage
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import java.nio.file.Files
import java.time.Duration
import java.util.UUID

/** Chaves deterministicas dos ficheiros de publicacao de um job. */
object ExportKeys {
    /** Copia SEM marca de agua (privada: nunca e assinada para o utilizador). Fora da pasta do job para nao entrar em `all`. */
    fun clean(user: UUID, job: UUID) = "results/$user/$job.clean.mp4"
    fun master(user: UUID, job: UUID) = "results/$user/$job/master.mp4"
    fun feed(user: UUID, job: UUID) = "results/$user/$job/feed_4x5.mp4"
    fun cover(user: UUID, job: UUID, n: Int) = "results/$user/$job/cover_$n.jpg"
    fun all(user: UUID, job: UUID, covers: Int) = listOf(master(user, job), feed(user, job)) + (1..covers).map { cover(user, job, it) }
}

data class ExportView(
    val ready: Boolean,
    /** 1080x1920, 9:16: Reels, TikTok, Facebook e YouTube Shorts. */
    val masterUrl: String?,
    /** 1080x1350, 4:5: feed do Instagram e do Facebook. */
    val feedUrl: String?,
    /** Capas candidatas (1080x1920). */
    val coverUrls: List<String>,
)

@Service
class ExportService(
    private val jdbc: JdbcClient,
    private val storage: ObjectStorage,
    private val exporter: VideoExporter,
    private val props: com.motionme.config.AppProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    /** Gera os ficheiros de publicacao dos jobs ja arquivados. Falha de um job nao afeta os outros nem o video original. */
    fun exportPending(limit: Int = 1): Int {
        val rows = jdbc.sql(
            """UPDATE generation_jobs SET claimed_at = now(), export_attempts = export_attempts + 1 WHERE id IN (
                 SELECT id FROM generation_jobs
                 WHERE status = 'SUCCEEDED' AND result_key IS NOT NULL AND export_ready_at IS NULL AND purged_at IS NULL
                   AND export_attempts < 3 AND (claimed_at IS NULL OR claimed_at < now() - interval '10 minutes')
                 ORDER BY updated_at LIMIT :n FOR UPDATE SKIP LOCKED)
               RETURNING id, user_id, result_key""",
        ).param("n", limit).query { rs, _ -> Triple(rs.getObject(1, UUID::class.java), rs.getObject(2, UUID::class.java), rs.getString(3)) }.list()
        var done = 0
        for ((job, user, key) in rows) {
            try {
                export(job, user, key)
                done++
            } catch (e: Exception) {
                log.warn("event=export_failed job={} reason={}", job, e.message)
            }
        }
        return done
    }

    internal fun export(job: UUID, user: UUID, resultKey: String) {
        val src = Files.createTempFile("export-src-", ".mp4")
        var files: com.motionme.media.ExportFiles? = null
        val uploaded = ArrayList<String>()
        try {
            storage.download(resultKey, src)
            files = exporter.export(src)
            fun up(key: String, path: java.nio.file.Path, type: String) {
                Files.newInputStream(path).use { storage.put(key, type, it, Files.size(path)) }
                uploaded += key
            }
            up(ExportKeys.master(user, job), files.master, "video/mp4")
            up(ExportKeys.feed(user, job), files.feed, "video/mp4")
            files.covers.forEachIndexed { i, c -> up(ExportKeys.cover(user, job, i + 1), c, "image/jpeg") }
            val n = jdbc.sql(
                "UPDATE generation_jobs SET export_ready_at = now(), cover_count = :c WHERE id = :id AND export_ready_at IS NULL AND purged_at IS NULL",
            ).param("c", files.covers.size).param("id", job).update()
            if (n == 0) uploaded.forEach { runCatching { storage.delete(it) } } // purgado a meio: sem objetos orfaos
            else log.info("event=export_ready job={} covers={}", job, files.covers.size)
        } catch (e: Exception) {
            uploaded.forEach { runCatching { storage.delete(it) } }
            throw e
        } finally {
            files?.cleanup()
            runCatching { Files.deleteIfExists(src) }
        }
    }

    fun view(userId: UUID, jobId: UUID): ExportView {
        val row = jdbc.sql(
            "SELECT export_ready_at, cover_count, purged_at, expires_at FROM generation_jobs WHERE id = :id AND user_id = :u",
        ).param("id", jobId).param("u", userId).query { rs, _ ->
            arrayOf(rs.getTimestamp(1), rs.getInt(2), rs.getTimestamp(3), rs.getTimestamp(4))
        }.optional().orElseThrow { NotFoundException("Job $jobId not found") }
        val expired = row[2] != null || (row[3] as java.sql.Timestamp?)?.toInstant()?.isBefore(java.time.Instant.now()) == true
        if (row[0] == null || expired) return ExportView(false, null, null, emptyList())
        val ttl = Duration.ofHours(2)
        val tag = jobId.toString().take(8)
        val brand = props.brandSlug
        return ExportView(
            ready = true,
            masterUrl = storage.presignGet(ExportKeys.master(userId, jobId), ttl, "$brand-$tag-9x16-1080.mp4"),
            feedUrl = storage.presignGet(ExportKeys.feed(userId, jobId), ttl, "$brand-$tag-feed-4x5.mp4"),
            coverUrls = (1..(row[1] as Int)).map { storage.presignGet(ExportKeys.cover(userId, jobId, it), ttl, "$brand-$tag-capa-$it.jpg") },
        )
    }
}
