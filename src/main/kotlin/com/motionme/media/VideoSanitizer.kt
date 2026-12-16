package com.motionme.media

import com.motionme.config.AppProperties
import com.motionme.exception.BadRequestException
import com.motionme.exception.TooManyRequestsException
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.stereotype.Component
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

enum class VideoFormat(val contentType: String, val ext: String, val muxer: String) {
    MP4("video/mp4", "mp4", "mp4"),
    MOV("video/quicktime", "mov", "mov"),
}

/** Resultado em arquivo temporario; o chamador DEVE chamar [close] (apaga o diretorio de trabalho). */
class SanitizedVideo(val file: Path, private val workDir: Path) : AutoCloseable {
    val size: Long get() = Files.size(file)
    override fun close() {
        runCatching { workDir.toFile().deleteRecursively() }
    }
}

/**
 * Remove metadados do video de referencia (GPS, titulo, modelo do aparelho, data, faixas de dados/timecode, capitulos,
 * capa) REMUXANDO com ffmpeg: o arquivo e reescrito so com a 1a faixa de video e a 1a de audio. Os dados das faixas
 * descartadas nao ficam no arquivo (apagar so os atomos deixaria GPS de faixas embutidas dentro do mdat).
 *
 * Hardening do processo (ffmpeg parseia entrada nao confiavel):
 *  - `-c copy`: so demuxer + muxer rodam, nenhum decoder (grande parte da superficie de CVEs de ffmpeg fica fora);
 *  - `-protocol_whitelist file`: sem rede nem concat/subfile/http, mesmo se o arquivo referenciar URLs;
 *  - formato de entrada forcado (`-f`) conforme a deteccao por magic bytes, sem autodeteccao;
 *  - ambiente limpo, sem stdin, timeout duro, diretorio privado (0700), saida com limite de tamanho, max 2 em paralelo;
 *  - o container ja roda non-root, read-only, sem capabilities e com limite de memoria/pids.
 * Rotacao do celular (display matrix) e preservada por ser side data da faixa, nao metadado.
 */
@Component
class VideoSanitizer(private val props: AppProperties) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val permits = Semaphore(2)

    fun sanitize(input: Path, format: VideoFormat, maxBytes: Long): SanitizedVideo {
        if (!permits.tryAcquire(10, TimeUnit.SECONDS)) throw TooManyRequestsException("Video processing is busy, try again")
        val dir = Files.createTempDirectory("mm-video-", *dirAttrs())
        try {
            val src = dir.resolve("in.${format.ext}")
            val out = dir.resolve("out.${format.ext}")
            Files.copy(input, src)
            run(src, out, format)
            val size = Files.size(out)
            if (size <= 0 || size > maxBytes) throw BadRequestException("Invalid or unsupported video")
            Files.delete(src)
            return SanitizedVideo(out, dir)
        } catch (e: Throwable) {
            runCatching { dir.toFile().deleteRecursively() }
            throw e
        } finally {
            permits.release()
        }
    }

    private fun run(src: Path, out: Path, format: VideoFormat) {
        val cmd = listOf(
            props.media.ffmpegPath, "-nostdin", "-hide_banner", "-loglevel", "error", "-y",
            "-protocol_whitelist", "file", "-f", format.muxer, "-i", src.toString(),
            "-map", "0:v:0", "-map", "0:a:0?",
            "-c", "copy",
            "-map_metadata", "-1", "-map_metadata:s:v", "-1", "-map_metadata:s:a", "-1", "-map_chapters", "-1",
            "-t", props.pricing.maxVideoSeconds.toString(),
            "-fflags", "+bitexact", "-flags:v", "+bitexact", "-flags:a", "+bitexact",
            "-movflags", "+faststart", "-threads", "1",
            "-f", format.muxer, out.toString(),
        )
        val pb = ProcessBuilder(cmd).directory(src.parent.toFile()).redirectErrorStream(true)
        pb.environment().clear()
        val proc = try {
            pb.start()
        } catch (e: IOException) {
            throw IllegalStateException("ffmpeg is not available", e)
        }
        // Drena a saida (limitada) em outra thread para o processo nunca bloquear num pipe cheio.
        val logTail = StringBuilder()
        val drain = Thread.ofVirtual().start {
            proc.inputStream.use { s ->
                val buf = ByteArray(1024)
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    if (logTail.length < 2000) logTail.append(String(buf, 0, n, Charsets.UTF_8))
                }
            }
        }
        if (!proc.waitFor(props.media.timeoutSeconds, TimeUnit.SECONDS)) {
            proc.destroyForcibly().waitFor(5, TimeUnit.SECONDS)
            log.warn("ffmpeg timed out and was killed")
            throw BadRequestException("Video processing took too long")
        }
        drain.join(2000)
        if (proc.exitValue() != 0) {
            log.warn("ffmpeg rejected an upload (exit {}): {}", proc.exitValue(), logTail.toString().take(300).replace('\n', ' '))
            throw BadRequestException("Invalid or unsupported video")
        }
    }

    private fun dirAttrs() =
        if (Files.getFileStore(Path.of(System.getProperty("java.io.tmpdir"))).supportsFileAttributeView("posix"))
            arrayOf(java.nio.file.attribute.PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")))
        else emptyArray()
}

/** Falha o boot se o ffmpeg nao existe (senao todo upload de video quebraria so em runtime). */
@Component
class FfmpegGuard(private val props: AppProperties) : ApplicationRunner {
    override fun run(args: ApplicationArguments) {
        if (!props.media.ffmpegRequired) return
        val ok = try {
            val p = ProcessBuilder(props.media.ffmpegPath, "-version").redirectErrorStream(true).start()
            p.inputStream.readAllBytes()
            p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0
        } catch (e: Exception) {
            false
        }
        check(ok) { "ffmpeg not found at '${props.media.ffmpegPath}'. Install it or set FFMPEG_PATH (FFMPEG_REQUIRED=false only for tests)." }
    }
}
