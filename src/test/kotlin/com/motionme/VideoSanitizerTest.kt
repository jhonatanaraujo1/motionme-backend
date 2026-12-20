package com.motionme

import com.motionme.config.AppProperties
import com.motionme.exception.BadRequestException
import com.motionme.media.VideoFormat
import com.motionme.media.VideoSanitizer
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

object Ffmpeg {
    val available: Boolean by lazy {
        try {
            val p = ProcessBuilder("ffmpeg", "-version").redirectErrorStream(true).start()
            p.inputStream.readAllBytes(); p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0
        } catch (e: Exception) { false }
    }

    /** Gera um video minimo com metadados "sensiveis" em varios niveis. */
    fun dirtyVideo(dir: Path, ext: String): Path {
        val out = dir.resolve("dirty.$ext")
        val cmd = listOf(
            "ffmpeg", "-y", "-loglevel", "error",
            "-f", "lavfi", "-i", "testsrc=d=1:s=64x64:r=10", "-f", "lavfi", "-i", "sine=d=1",
            "-c:v", "mpeg4", "-c:a", "aac",
            "-metadata", "title=SECRET-TITLE", "-metadata", "location=+23.5505-046.6333/",
            "-metadata", "com.apple.quicktime.model=SECRET-IPHONE", "-metadata", "comment=SECRET-COMMENT",
            "-metadata:s:v", "handler_name=SECRET-HANDLER", "-metadata:s:a", "title=SECRET-AUDIO-TITLE",
            "-movflags", "use_metadata_tags", out.toString(),
        )
        val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
        val log = String(p.inputStream.readAllBytes())
        check(p.waitFor() == 0) { "fixture failed: $log" }
        return out
    }
}

class VideoSanitizerTest {
    private val props = AppProperties::class.java.let {
        // So o bloco media importa para o sanitizador; os demais campos nao sao lidos aqui.
        val unsafe = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe
        @Suppress("UNCHECKED_CAST")
        val p = unsafe.allocateInstance(it) as AppProperties
        val f = it.getDeclaredField("media").apply { isAccessible = true }
        f.set(p, AppProperties.Media("ffmpeg", true, 60))
        // O sanitizador le o limite de duracao do bloco pricing (10 s, o valor por defeito de producao).
        it.getDeclaredField("pricing").apply { isAccessible = true }.set(p, AppProperties.Pricing(minMargin = 1.5))
        p
    }
    private val sanitizer = VideoSanitizer(props)
    private val secrets = listOf("SECRET-TITLE", "SECRET-IPHONE", "SECRET-COMMENT", "SECRET-HANDLER", "SECRET-AUDIO-TITLE", "+23.5505", "046.6333")

    private fun has(bytes: ByteArray, s: String) = String(bytes, Charsets.ISO_8859_1).contains(s)

    companion object {
        @JvmStatic @BeforeAll fun needFfmpeg() = assumeTrue(Ffmpeg.available, "ffmpeg not installed: video tests skipped")
    }

    @Test
    fun `fixture really carries the secrets`() {
        val dir = Files.createTempDirectory("vt")
        val dirty = Files.readAllBytes(Ffmpeg.dirtyVideo(dir, "mp4"))
        assertTrue(secrets.take(5).all { has(dirty, it) }, "fixture must contain secrets before sanitizing")
    }

    @Test
    fun `mp4 and mov lose all metadata but keep video and audio`() {
        for ((ext, fmt) in listOf("mp4" to VideoFormat.MP4, "mov" to VideoFormat.MOV)) {
            val dir = Files.createTempDirectory("vt")
            val dirty = Ffmpeg.dirtyVideo(dir, ext)
            sanitizer.sanitize(dirty, fmt, 10_000_000).use { clean ->
                val bytes = Files.readAllBytes(clean.file)
                secrets.forEach { assertFalse(has(bytes, it), "$ext still contains $it") }
                assertTrue(bytes.size > 1000)
                val probe = ProcessBuilder("ffmpeg", "-v", "error", "-i", clean.file.toString(), "-f", "null", "-").redirectErrorStream(true).start()
                val msg = String(probe.inputStream.readAllBytes())
                assertEquals(0, probe.waitFor(), "output must decode cleanly: $msg")
            }
        }
    }

    @Test
    fun `work directory is removed after close`() {
        val dir = Files.createTempDirectory("vt")
        val clean = sanitizer.sanitize(Ffmpeg.dirtyVideo(dir, "mp4"), VideoFormat.MP4, 10_000_000)
        val parent = clean.file.parent
        assertTrue(Files.exists(parent))
        clean.close()
        assertFalse(Files.exists(parent))
    }

    @Test
    fun `garbage that looks like mp4 is rejected`() {
        val f = Files.createTempFile("vt", ".mp4")
        Files.write(f, byteArrayOf(0, 0, 0, 24) + "ftypisom".toByteArray() + ByteArray(64) { 7 })
        assertThrows<BadRequestException> { sanitizer.sanitize(f, VideoFormat.MP4, 10_000_000) }
    }

    @Test
    fun `output above the size limit is rejected`() {
        val dir = Files.createTempDirectory("vt")
        assertThrows<BadRequestException> { sanitizer.sanitize(Ffmpeg.dirtyVideo(dir, "mp4"), VideoFormat.MP4, 100) }
    }
}
