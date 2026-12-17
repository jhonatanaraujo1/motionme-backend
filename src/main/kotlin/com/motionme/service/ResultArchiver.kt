package com.motionme.service

import com.motionme.config.AppProperties
import com.motionme.storage.ObjectStorage
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.util.UUID

/** Descarrega um URL para um ficheiro local. Separado para os testes nao precisarem de rede. */
fun interface ResultDownloader {
    /** Devolve o Content-Type. Lanca IOException se exceder [maxBytes] ou se a resposta nao for 200. */
    fun download(uri: URI, maxBytes: Long, sink: Path): String
}

@Component
class HttpResultDownloader : ResultDownloader {
    // Sem redirecionamentos: um 302 para fora da allowlist contornaria a validacao de host.
    private val http = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NEVER)
        .connectTimeout(Duration.ofSeconds(10))
        .build()

    override fun download(uri: URI, maxBytes: Long, sink: Path): String {
        val req = HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(3)).GET().build()
        val resp = http.send(req, HttpResponse.BodyHandlers.ofInputStream())
        resp.body().use { body ->
            if (resp.statusCode() != 200) throw IOException("status ${resp.statusCode()}")
            val declared = resp.headers().firstValueAsLong("content-length").orElse(-1)
            if (declared > maxBytes) throw IOException("too large: $declared")
            Files.newOutputStream(sink).use { out ->
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = body.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) throw IOException("too large (stream)")
                    out.write(buf, 0, n)
                }
            }
        }
        return resp.headers().firstValue("content-type").orElse("")
    }
}

/**
 * Copia o video final do CDN do provedor para o nosso bucket (o CDN da fal guarda so ~7 dias; prometemos 90).
 * O URL vem de terceiros: so https, so hosts da allowlist, sem redirecionamentos, tamanho maximo, e o ficheiro
 * tem de ser MP4 de verdade (assinatura "ftyp"). Falhas nao tocam no job: ele continua SUCCEEDED com o link original
 * e o worker volta a tentar ate `max-archive-attempts`.
 */
@Component
class ResultArchiver(
    private val jdbc: JdbcClient,
    private val storage: ObjectStorage,
    private val downloader: ResultDownloader,
    private val props: AppProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun archivePending(limit: Int = 5): Int {
        // Reserva atomica (lease de 10 min): duas replicas nunca descarregam o mesmo resultado em simultaneo.
        val rows = jdbc.sql(
            """UPDATE generation_jobs SET claimed_at = now(), archive_attempts = archive_attempts + 1 WHERE id IN (
                 SELECT id FROM generation_jobs
                 WHERE status = 'SUCCEEDED' AND result_key IS NULL AND result_url IS NOT NULL AND purged_at IS NULL
                   AND archive_attempts < :max AND (claimed_at IS NULL OR claimed_at < now() - interval '10 minutes')
                 ORDER BY updated_at LIMIT :n FOR UPDATE SKIP LOCKED)
               RETURNING id, user_id, result_url""",
        ).param("max", props.library.maxArchiveAttempts).param("n", limit)
            .query { rs, _ -> Triple(rs.getObject(1, UUID::class.java), rs.getObject(2, UUID::class.java), rs.getString(3)) }.list()
        var done = 0
        for ((jobId, userId, url) in rows) {
            try {
                archive(jobId, userId, url)
                jdbc.sql("UPDATE generation_jobs SET claimed_at = NULL WHERE id = :id").param("id", jobId).update()
                done++
            } catch (e: Exception) {
                log.warn("event=result_archive_failed job={} reason={}", jobId, e.message)
            }
        }
        return done
    }

    internal fun archive(jobId: UUID, userId: UUID, url: String) {
        val uri = URI.create(url)
        require(uri.scheme == "https") { "scheme" }
        val host = uri.host?.lowercase() ?: throw IllegalArgumentException("host")
        require(props.library.archiveHosts.any { host == it || host.endsWith(".$it") }) { "host not allowed: $host" }

        val tmp = Files.createTempFile("result-", ".mp4")
        try {
            val type = downloader.download(uri, props.library.maxResultBytes, tmp).substringBefore(';').trim().lowercase()
            require(type == "video/mp4" || type == "application/octet-stream" || type.isEmpty()) { "content-type $type" }
            val size = Files.size(tmp)
            require(size in 1024..props.library.maxResultBytes) { "size $size" }
            Files.newInputStream(tmp).use { head ->
                val h = head.readNBytes(12)
                require(h.size >= 12 && String(h, 4, 4, Charsets.ISO_8859_1) == "ftyp") { "not an mp4" }
            }
            val key = "results/$userId/$jobId.mp4"
            Files.newInputStream(tmp).use { storage.put(key, "video/mp4", it, size) }
            val updated = jdbc.sql("UPDATE generation_jobs SET result_key = :k WHERE id = :id AND result_key IS NULL AND purged_at IS NULL")
                .param("k", key).param("id", jobId).update()
            // Se o job foi purgado/apagado a meio da copia, nao deixa objeto orfao.
            if (updated == 0) storage.delete(key) else log.info("event=result_archived job={} bytes={}", jobId, size)
        } finally {
            runCatching { Files.deleteIfExists(tmp) }
        }
    }
}
