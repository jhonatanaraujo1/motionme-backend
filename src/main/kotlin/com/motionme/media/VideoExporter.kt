package com.motionme.media

import com.motionme.config.AppProperties
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.awt.image.BufferedImage
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.math.abs

data class ExportFiles(val dir: Path, val master: Path, val feed: Path, val covers: List<Path>) {
    fun cleanup() { runCatching { dir.toFile().deleteRecursively() } }
}

data class VideoInfo(val width: Int, val height: Int, val durationSeconds: Double)

/**
 * Gera os ficheiros de publicacao a partir do video final do provedor (spec em memory/spec-formato-video.md):
 *  - master 1080x1920, 9:16, H.264 High, MP4 faststart: serve Reels, TikTok, Facebook e Shorts (um ficheiro, 4 redes);
 *  - feed 1080x1350 (4:5) com o video INTEIRO sobre fundo desfocado (o corte ao centro cortaria a cabeca);
 *  - 6 capas candidatas, a mais nitida (sem motion blur) de cada sexto do video, em 1080x1920.
 * A zona segura das redes e so um guia no ecra, nunca queimada no video.
 *
 * Aqui ha DECODERS a correr sobre um ficheiro de terceiros (o remux do VideoSanitizer nao tinha). Mitigacoes:
 * entrada so de ficheiro local (`-protocol_whitelist file`), ambiente limpo, sem stdin, timeout duro, 1 export de cada vez,
 * dimensoes e duracao validadas por ffprobe antes de codificar, diretorio privado 0700, container non-root e read-only.
 */
@Component
class VideoExporter(private val props: AppProperties) : VideoStamper {
    private val log = LoggerFactory.getLogger(javaClass)
    private val permits = Semaphore(1)
    private val ffmpeg get() = props.media.ffmpegPath
    private val ffprobe get() = props.media.ffmpegPath.replace(Regex("ffmpeg(\\.exe)?$"), "ffprobe$1")
    private val timeoutSeconds = maxOf(props.media.timeoutSeconds * 4, 300L)

    fun probe(src: Path): VideoInfo {
        val out = exec(
            listOf(
                ffprobe, "-v", "error", "-protocol_whitelist", "file", "-select_streams", "v:0",
                "-show_entries", "stream=width,height:format=duration", "-of", "default=nw=1", src.toString(),
            ),
            30,
        )
        val kv = out.lines().mapNotNull { l -> l.split("=", limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        val w = kv["width"]?.toIntOrNull() ?: throw IOException("no video stream")
        val h = kv["height"]?.toIntOrNull() ?: throw IOException("no video stream")
        val d = kv["duration"]?.toDoubleOrNull() ?: throw IOException("no duration")
        if (w !in 256..4096 || h !in 256..4096) throw IOException("unsupported size ${w}x$h")
        if (d !in 0.5..60.0) throw IOException("unsupported duration $d")
        return VideoInfo(w, h, d)
    }

    fun export(src: Path): ExportFiles {
        if (!permits.tryAcquire(30, TimeUnit.SECONDS)) throw IOException("export busy")
        val dir = Files.createTempDirectory("mm-export-", *dirAttrs())
        try {
            val info = probe(src)
            val master = dir.resolve("master.mp4")
            val feed = dir.resolve("feed_4x5.mp4")
            encode(src, master, fit(info, 1080, 1920, sharpen = true), preset = "slow", crf = 17)
            encode(src, feed, fit(info, 1080, 1350, sharpen = false), preset = "medium", crf = 18)
            val covers = covers(src, info, dir)
            return ExportFiles(dir, master, feed, covers)
        } catch (e: Throwable) {
            runCatching { dir.toFile().deleteRecursively() }
            throw e
        } finally {
            permits.release()
        }
    }

    /**
     * Marca da casa no canto inferior direito, acima da zona onde as redes poem legenda e botoes. Re-codifica o video
     * (nao ha como sobrepor sem re-codificar): mesma qualidade alvo do master (crf 18); o som e re-codificado em AAC.
     * Mesmas defesas do export: so ficheiros locais, ambiente limpo, timeout duro, 1 trabalho de cada vez.
     */
    override fun stamp(src: Path, dst: Path) {
        if (!permits.tryAcquire(30, TimeUnit.SECONDS)) throw IOException("export busy")
        try {
            val info = probe(src)
            exec(
                listOf(
                    ffmpeg, "-nostdin", "-hide_banner", "-loglevel", "error", "-y",
                    "-protocol_whitelist", "file", "-i", src.toString(),
                    "-protocol_whitelist", "file", "-i", logo.toString(),
                    "-filter_complex", stampGraph(info), "-map", "[v]", "-map", "0:a:0?",
                    "-c:v", "libx264", "-preset", "medium", "-crf", "18", "-profile:v", "high", "-pix_fmt", "yuv420p",
                    "-c:a", "aac", "-b:a", "192k", "-ar", "48000",
                    "-map_metadata", "-1", "-map_chapters", "-1", "-t", "60",
                    "-fflags", "+bitexact", "-flags:v", "+bitexact", "-flags:a", "+bitexact",
                    "-movflags", "+faststart", "-threads", "2", dst.toString(),
                ),
                timeoutSeconds,
            )
            if (Files.size(dst) < 1024) throw IOException("empty stamped video")
        } finally {
            permits.release()
        }
    }

    /** Logotipo da marca atual; sem ficheiro para esse nome, o simbolo sozinho. Nunca o nome antigo num video novo. */
    internal fun logoResource(): String =
        "/watermark/${props.brandSlug}.png".takeIf { VideoExporter::class.java.getResource(it) != null } ?: "/watermark/simbolo.png"

    /** Copia o logotipo (recurso do jar) para um ficheiro privado, uma vez: o ffmpeg precisa de um caminho local. */
    private val logo: Path by lazy {
        val attrs = if (Files.getFileStore(Path.of(System.getProperty("java.io.tmpdir"))).supportsFileAttributeView("posix"))
            arrayOf(java.nio.file.attribute.PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
        else emptyArray()
        val f = Files.createTempFile("mm-watermark-", ".png", *attrs)
        val res = VideoExporter::class.java.getResourceAsStream(logoResource()) ?: throw IOException("watermark resource missing")
        res.use { Files.copy(it, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
        f.toFile().deleteOnExit()
        f
    }

    /**
     * Grafo da marca: logotipo com 30% da largura do video, a 4% da margem direita e a 12% da altura do fundo.
     * Funcao pura (sem ffmpeg) para se testar o enquadramento: largura PAR (exigencia do x264) e dentro do ecra.
     */
    internal fun stampGraph(info: VideoInfo): String {
        val raw = (info.width * 0.30).toInt().coerceAtLeast(120)
        val w = raw - raw % 2
        val mx = (info.width * 0.04).toInt()
        val my = (info.height * 0.12).toInt()
        return "[1:v]format=rgba,scale=$w:-2[wm];[0:v][wm]overlay=x=W-w-$mx:y=H-h-$my:format=auto,format=yuv420p[v]"
    }

    /**
     * Enquadra o video em w x h. Se a proporcao ja e a do destino (tolerancia 2%): ampliar e cortar so as
     * margens de arredondamento (ex.: 1072x1920 -> 1080x1920). Senao: video inteiro sobre fundo desfocado.
     * `cas` devolve a nitidez perdida ao ampliar (so no master). Saida do grafo: [v].
     */
    internal fun fit(info: VideoInfo, w: Int, h: Int, sharpen: Boolean): String {
        val target = w.toDouble() / h
        val ratio = info.width.toDouble() / info.height
        val cas = if (sharpen) ",cas=0.5" else ""
        return if (abs(ratio / target - 1.0) <= 0.02) {
            "[0:v]scale=$w:$h:force_original_aspect_ratio=increase:flags=lanczos,crop=$w:$h$cas,setsar=1[v]"
        } else {
            "[0:v]split[a][b];" +
                "[a]scale=$w:$h:force_original_aspect_ratio=increase,crop=$w:$h,boxblur=40:4[bg];" +
                "[b]scale=$w:$h:force_original_aspect_ratio=decrease:flags=lanczos[fg];" +
                "[bg][fg]overlay=(W-w)/2:(H-h)/2$cas,setsar=1[v]"
        }
    }

    private fun encode(src: Path, out: Path, graph: String, preset: String, crf: Int) {
        exec(
            listOf(
                ffmpeg, "-nostdin", "-hide_banner", "-loglevel", "error", "-y",
                "-protocol_whitelist", "file", "-i", src.toString(),
                "-filter_complex", graph, "-map", "[v]", "-map", "0:a:0?",
                "-c:v", "libx264", "-preset", preset, "-crf", crf.toString(), "-maxrate", "14M", "-bufsize", "28M",
                "-profile:v", "high", "-pix_fmt", "yuv420p",
                "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709",
                "-c:a", "aac", "-b:a", "192k", "-ar", "48000",
                "-map_metadata", "-1", "-map_chapters", "-1", "-t", "60",
                "-fflags", "+bitexact", "-flags:v", "+bitexact", "-flags:a", "+bitexact",
                "-movflags", "+faststart", "-threads", "2", out.toString(),
            ),
            timeoutSeconds,
        )
        if (Files.size(out) < 1024) throw IOException("empty export")
    }

    /** 6 capas: divide o video em 6 partes e, em cada uma, escolhe o quadro mais nitido entre 3 candidatos. */
    private fun covers(src: Path, info: VideoInfo, dir: Path): List<Path> {
        val parts = 6
        val from = info.durationSeconds * 0.06
        val span = info.durationSeconds * 0.88
        val graph = fit(info, 1080, 1920, sharpen = true)
        val result = ArrayList<Path>()
        for (i in 0 until parts) {
            val best = (0 until 3).map { j ->
                val t = from + span * (i + (j + 0.5) / 3.0) / parts
                val probe = dir.resolve("probe_${i}_$j.jpg")
                runCatching {
                    exec(listOf(ffmpeg, "-nostdin", "-hide_banner", "-loglevel", "error", "-y", "-protocol_whitelist", "file",
                        "-ss", "%.3f".format(java.util.Locale.ROOT, t), "-i", src.toString(), "-frames:v", "1",
                        "-vf", "scale=270:480", "-q:v", "4", probe.toString()), 30)
                    t to sharpness(probe)
                }.getOrNull().also { runCatching { Files.deleteIfExists(probe) } }
            }.filterNotNull().maxByOrNull { it.second } ?: continue
            val cover = dir.resolve("cover_${result.size + 1}.jpg")
            exec(listOf(ffmpeg, "-nostdin", "-hide_banner", "-loglevel", "error", "-y", "-protocol_whitelist", "file",
                "-ss", "%.3f".format(java.util.Locale.ROOT, best.first), "-i", src.toString(), "-frames:v", "1",
                "-filter_complex", graph, "-map", "[v]", "-q:v", "2", "-map_metadata", "-1", cover.toString()), 60)
            result.add(cover)
        }
        if (result.isEmpty()) throw IOException("no cover could be extracted")
        return result
    }

    /** Variancia do laplaciano em cinzento: quadros com motion blur ou desfocados pontuam baixo. */
    internal fun sharpness(jpg: Path): Double {
        val img: BufferedImage = Files.newInputStream(jpg).use { ImageIO.read(it) } ?: return 0.0
        val w = img.width
        val h = img.height
        val g = IntArray(w * h) { i -> val p = img.getRGB(i % w, i / w); ((p shr 16 and 255) * 3 + (p shr 8 and 255) * 6 + (p and 255)) / 10 }
        var sum = 0.0
        var sum2 = 0.0
        var n = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val l = 4 * g[y * w + x] - g[y * w + x - 1] - g[y * w + x + 1] - g[(y - 1) * w + x] - g[(y + 1) * w + x]
            sum += l; sum2 += l.toDouble() * l; n++
        }
        if (n == 0) return 0.0
        val mean = sum / n
        return sum2 / n - mean * mean
    }

    private fun exec(cmd: List<String>, timeout: Long): String {
        val pb = ProcessBuilder(cmd).redirectErrorStream(false)
        pb.environment().clear()
        val proc = try { pb.start() } catch (e: IOException) { throw IllegalStateException("ffmpeg is not available", e) }
        val stdout = StringBuilder()
        val stderr = StringBuilder()
        val t1 = Thread.ofVirtual().start { proc.inputStream.use { s -> val b = ByteArray(2048); while (true) { val n = s.read(b); if (n < 0) break; if (stdout.length < 8000) stdout.append(String(b, 0, n)) } } }
        val t2 = Thread.ofVirtual().start { proc.errorStream.use { s -> val b = ByteArray(2048); while (true) { val n = s.read(b); if (n < 0) break; if (stderr.length < 2000) stderr.append(String(b, 0, n)) } } }
        if (!proc.waitFor(timeout, TimeUnit.SECONDS)) {
            proc.destroyForcibly().waitFor(5, TimeUnit.SECONDS)
            throw IOException("ffmpeg timed out")
        }
        t1.join(2000); t2.join(2000)
        if (proc.exitValue() != 0) {
            log.warn("ffmpeg export failed (exit {}): {}", proc.exitValue(), stderr.toString().take(300).replace('\n', ' '))
            throw IOException("ffmpeg failed")
        }
        return stdout.toString()
    }

    private fun dirAttrs() =
        if (Files.getFileStore(Path.of(System.getProperty("java.io.tmpdir"))).supportsFileAttributeView("posix"))
            arrayOf(java.nio.file.attribute.PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")))
        else emptyArray()
}
