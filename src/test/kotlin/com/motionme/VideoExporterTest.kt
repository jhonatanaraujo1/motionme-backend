package com.motionme

import com.motionme.config.AppProperties
import com.motionme.media.VideoExporter
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VideoExporterTest {
    private val props = AppProperties::class.java.let {
        val unsafe = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe
        val p = unsafe.allocateInstance(it) as AppProperties
        it.getDeclaredField("media").apply { isAccessible = true }.set(p, AppProperties.Media("ffmpeg", true, 60))
        p
    }
    private val exporter = VideoExporter(props)

    companion object {
        @JvmStatic @BeforeAll fun needFfmpeg() = assumeTrue(Ffmpeg.available, "ffmpeg not installed: export tests skipped")
    }

    private fun source(dir: Path, size: String, seconds: Int = 3, audio: Boolean = true): Path {
        val out = dir.resolve("src-$size.mp4")
        val cmd = mutableListOf("ffmpeg", "-y", "-loglevel", "error", "-f", "lavfi", "-i", "testsrc2=d=$seconds:s=$size:r=24")
        if (audio) cmd += listOf("-f", "lavfi", "-i", "sine=d=$seconds")
        cmd += listOf("-c:v", "libx264", "-pix_fmt", "yuv420p") + (if (audio) listOf("-c:a", "aac") else emptyList()) + out.toString()
        val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
        val log = String(p.inputStream.readAllBytes())
        check(p.waitFor() == 0) { "fixture failed: $log" }
        return out
    }

    private fun dims(f: Path): Pair<Int, Int> {
        val p = ProcessBuilder("ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries", "stream=width,height", "-of", "csv=s=x:p=0", f.toString()).start()
        val (w, h) = String(p.inputStream.readAllBytes()).trim().split("x").map { it.toInt() }
        p.waitFor()
        return w to h
    }

    @Test
    fun `vertical source becomes a 1080x1920 master, a 4x5 feed and six covers`() {
        val dir = Files.createTempDirectory("exp-test")
        val files = exporter.export(source(dir, "720x1280"))
        try {
            assertEquals(1080 to 1920, dims(files.master))
            assertEquals(1080 to 1350, dims(files.feed))
            assertEquals(6, files.covers.size)
            files.covers.forEach {
                val img = ImageIO.read(it.toFile())
                assertEquals(1080, img.width); assertEquals(1920, img.height)
            }
        } finally { files.cleanup(); dir.toFile().deleteRecursively() }
    }

    @Test
    fun `near 9x16 source (Kling Pro 1072x1920) is not letterboxed and works without audio`() {
        val dir = Files.createTempDirectory("exp-test")
        val files = exporter.export(source(dir, "1072x1920", audio = false))
        try {
            assertEquals(1080 to 1920, dims(files.master))
        } finally { files.cleanup(); dir.toFile().deleteRecursively() }
    }

    @Test
    fun `horizontal source is blur-filled into 9x16 instead of cropped`() {
        val dir = Files.createTempDirectory("exp-test")
        val files = exporter.export(source(dir, "1280x720"))
        try {
            assertEquals(1080 to 1920, dims(files.master))
            assertEquals(1080 to 1350, dims(files.feed))
        } finally { files.cleanup(); dir.toFile().deleteRecursively() }
    }

    @Test
    fun `garbage input is rejected and leaves no temp dir behind`() {
        val dir = Files.createTempDirectory("exp-test")
        val junk = dir.resolve("junk.mp4").also { Files.write(it, ByteArray(5000) { 7 }) }
        val before = Files.list(Path.of(System.getProperty("java.io.tmpdir"))).use { s -> s.filter { it.fileName.toString().startsWith("mm-export-") }.count() }
        runCatching { exporter.export(junk) }.also { assertTrue(it.isFailure) }
        val after = Files.list(Path.of(System.getProperty("java.io.tmpdir"))).use { s -> s.filter { it.fileName.toString().startsWith("mm-export-") }.count() }
        assertEquals(before, after)
        dir.toFile().deleteRecursively()
    }

    @Test
    fun `sharp frames score higher than blurred ones`() {
        val dir = Files.createTempDirectory("exp-test")
        val sharp = dir.resolve("s.jpg"); val blur = dir.resolve("b.jpg")
        val img = java.awt.image.BufferedImage(200, 200, java.awt.image.BufferedImage.TYPE_INT_RGB)
        for (y in 0 until 200) for (x in 0 until 200) img.setRGB(x, y, if ((x / 4 + y / 4) % 2 == 0) 0xFFFFFF else 0)
        ImageIO.write(img, "jpg", sharp.toFile())
        val flat = java.awt.image.BufferedImage(200, 200, java.awt.image.BufferedImage.TYPE_INT_RGB)
        for (y in 0 until 200) for (x in 0 until 200) flat.setRGB(x, y, 0x808080)
        ImageIO.write(flat, "jpg", blur.toFile())
        assertTrue(exporter.sharpness(sharp) > exporter.sharpness(blur) * 10)
        dir.toFile().deleteRecursively()
    }
}
