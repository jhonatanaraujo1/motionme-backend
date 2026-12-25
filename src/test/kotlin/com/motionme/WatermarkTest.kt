package com.motionme

import com.motionme.config.AppProperties
import com.motionme.media.VideoExporter
import com.motionme.media.VideoInfo
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun exporterWithFfmpeg(brand: String = "MotionMe"): VideoExporter {
    val unsafe = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe
    val p = unsafe.allocateInstance(AppProperties::class.java) as AppProperties
    AppProperties::class.java.getDeclaredField("media").apply { isAccessible = true }.set(p, AppProperties.Media("ffmpeg", true, 60))
    AppProperties::class.java.getDeclaredField("brandName").apply { isAccessible = true }.set(p, brand)
    return VideoExporter(p)
}

/** O enquadramento da marca e uma funcao pura: testa-se sempre, mesmo sem ffmpeg na maquina. */
class WatermarkGraphTest {
    private val exporter = exporterWithFfmpeg()

    @Test
    fun `logo is 30 percent of the width, even, 4 percent from the right and 12 percent from the bottom`() {
        val g = exporter.stampGraph(VideoInfo(720, 1280, 9.9))
        assertTrue("scale=216:-2" in g, g)
        assertTrue("x=W-w-28" in g, g)
        assertTrue("y=H-h-153" in g, g)
    }

    @Test
    fun `a new brand name never stamps the old logo`() {
        assertEquals("/watermark/motionme.png", exporterWithFfmpeg("MotionMe").logoResource())
        assertEquals("/watermark/selfiemotion.png", exporterWithFfmpeg("SelfieMotion").logoResource())
        assertEquals("/watermark/simbolo.png", exporterWithFfmpeg("Baila").logoResource())
        val old = VideoExporter::class.java.getResourceAsStream("/watermark/motionme.png").use { ImageIO.read(it) }
        val symbol = VideoExporter::class.java.getResourceAsStream("/watermark/simbolo.png").use { ImageIO.read(it) }
        assertEquals(old.width to old.height, symbol.width to symbol.height) // mesma tela: o enquadramento nao muda
        assertEquals(0, symbol.getRGB(symbol.width / 2, symbol.height / 2) ushr 24) // onde estava o nome, nada
    }

    @Test
    fun `logo width is always even (x264 requirement) and never tiny`() {
        for (w in listOf(256, 480, 721, 725, 1080, 1081)) {
            val width = Regex("scale=(\\d+):-2").find(exporter.stampGraph(VideoInfo(w, 1280, 5.0)))!!.groupValues[1].toInt()
            assertEquals(0, width % 2, "width $w -> $width")
            assertTrue(width >= 120, "width $w -> $width")
        }
    }
}

/** Com o ffmpeg a sério: o video sai igual (tamanho, duracao, som) e com a marca no canto certo. */
class WatermarkStampTest {
    private val exporter = exporterWithFfmpeg()

    companion object {
        @JvmStatic @BeforeAll fun needFfmpeg() = assumeTrue(Ffmpeg.available, "ffmpeg not installed: stamp test skipped")
    }

    private fun run(vararg cmd: String): String {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        val out = String(p.inputStream.readAllBytes())
        check(p.waitFor() == 0) { "${cmd.first()} failed: $out" }
        return out
    }

    private fun frame(video: Path, at: String, out: Path) =
        run("ffmpeg", "-y", "-loglevel", "error", "-ss", at, "-i", video.toString(), "-frames:v", "1", out.toString())

    @Test
    fun `stamp keeps size, duration and audio, and changes only the bottom-right corner`() {
        val dir = Files.createTempDirectory("wm-test")
        try {
            val src = dir.resolve("src.mp4")
            run("ffmpeg", "-y", "-loglevel", "error", "-f", "lavfi", "-i", "testsrc2=d=3:s=720x1280:r=24", "-f", "lavfi", "-i", "sine=d=3",
                "-c:v", "libx264", "-pix_fmt", "yuv420p", "-c:a", "aac", src.toString())
            val dst = dir.resolve("dst.mp4")
            exporter.stamp(src, dst)

            val a = exporter.probe(src)
            val b = exporter.probe(dst)
            assertEquals(a.width to a.height, b.width to b.height)
            assertTrue(abs(a.durationSeconds - b.durationSeconds) < 0.3, "duration ${a.durationSeconds} vs ${b.durationSeconds}")
            assertTrue("aac" in run("ffprobe", "-v", "error", "-select_streams", "a", "-show_entries", "stream=codec_name", "-of", "csv=p=0", dst.toString()))

            val fa = dir.resolve("a.png"); val fb = dir.resolve("b.png")
            frame(src, "1", fa); frame(dst, "1", fb)
            val ia = ImageIO.read(fa.toFile()); val ib = ImageIO.read(fb.toFile())
            // Canto da marca (x 476..692, y 1077..1127 a 720x1280): tem de mudar muito. Canto oposto: so ruido de re-codificacao.
            assertTrue(meanDiff(ia, ib, 476, 1077, 216, 50) > 12, "logo area should differ")
            assertTrue(meanDiff(ia, ib, 0, 0, 200, 200) < 6, "the rest of the frame must stay as it was")
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    private fun meanDiff(a: java.awt.image.BufferedImage, b: java.awt.image.BufferedImage, x0: Int, y0: Int, w: Int, h: Int): Double {
        var sum = 0L
        for (y in y0 until y0 + h) for (x in x0 until x0 + w) {
            val p = a.getRGB(x, y); val q = b.getRGB(x, y)
            sum += abs((p shr 16 and 255) - (q shr 16 and 255)) + abs((p shr 8 and 255) - (q shr 8 and 255)) + abs((p and 255) - (q and 255))
        }
        return sum.toDouble() / (w * h * 3)
    }
}
