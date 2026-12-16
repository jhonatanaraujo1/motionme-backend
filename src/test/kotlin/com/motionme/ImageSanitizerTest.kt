package com.motionme

import com.motionme.exception.BadRequestException
import com.motionme.media.ImageFormat
import com.motionme.media.ImageSanitizer
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.awt.image.BufferedImage
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ImageSanitizerTest {
    private val sanitizer = ImageSanitizer()
    private val img = ImageFixtures.halves(64, 32)

    private fun red(rgb: Int) = (rgb shr 16 and 0xFF) > 200 && (rgb and 0xFF) < 80
    private fun blue(rgb: Int) = (rgb and 0xFF) > 200 && (rgb shr 16 and 0xFF) < 80

    @Test
    fun `fixture really carries the secret before sanitizing`() {
        assertTrue(ImageFixtures.contains(ImageFixtures.jpegWithExif(img, 1), ImageFixtures.SECRET))
        assertTrue(ImageFixtures.contains(ImageFixtures.pngWithText(img), ImageFixtures.SECRET))
    }

    @Test
    fun `jpeg - exif, gps and trailing payload are gone and the image still decodes`() {
        val dirty = ImageFixtures.jpegWithExif(img, 1, trailing = "TRAILING-PAYLOAD-XYZ")
        val clean = sanitizer.sanitize(dirty, ImageFormat.JPEG).bytes
        assertFalse(ImageFixtures.contains(clean, ImageFixtures.SECRET))
        assertFalse(ImageFixtures.contains(clean, "TRAILING-PAYLOAD-XYZ"))
        assertFalse(ImageFixtures.contains(clean, "Exif"))
        val out = ImageFixtures.decode(clean)
        assertEquals(64, out.width); assertEquals(32, out.height)
        assertTrue(red(out.getRGB(8, 16))); assertTrue(blue(out.getRGB(56, 16)))
    }

    @Test
    fun `png - text chunks are gone and the image still decodes`() {
        val clean = sanitizer.sanitize(ImageFixtures.pngWithText(img), ImageFormat.PNG).bytes
        assertFalse(ImageFixtures.contains(clean, ImageFixtures.SECRET))
        assertFalse(ImageFixtures.contains(clean, "tEXt"))
        val out = ImageFixtures.decode(clean)
        assertTrue(red(out.getRGB(8, 16))); assertTrue(blue(out.getRGB(56, 16)))
    }

    @Test
    fun `exif orientation 6 is applied to the pixels before the tag is discarded`() {
        // girar 90 graus horario: a metade esquerda (vermelha) vai para o TOPO.
        val out = ImageFixtures.decode(sanitizer.sanitize(ImageFixtures.jpegWithExif(img, 6), ImageFormat.JPEG).bytes)
        assertEquals(32, out.width); assertEquals(64, out.height)
        assertTrue(red(out.getRGB(16, 8)), "top should be red")
        assertTrue(blue(out.getRGB(16, 56)), "bottom should be blue")
    }

    @Test
    fun `all eight orientations keep the pixel count and never throw`() {
        for (o in 1..8) {
            val out = ImageFixtures.decode(sanitizer.sanitize(ImageFixtures.jpegWithExif(img, o), ImageFormat.JPEG).bytes)
            val swapped = o in 5..8
            assertEquals(if (swapped) 32 else 64, out.width, "orientation $o")
            assertEquals(if (swapped) 64 else 32, out.height, "orientation $o")
        }
    }

    @Test
    fun `mirrored orientation 2 flips left and right`() {
        val out = ImageFixtures.decode(sanitizer.sanitize(ImageFixtures.jpegWithExif(img, 2), ImageFormat.JPEG).bytes)
        assertTrue(blue(out.getRGB(8, 16))); assertTrue(red(out.getRGB(56, 16)))
    }

    @Test
    fun `png transparency is preserved`() {
        val argb = BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB).also { it.setRGB(0, 0, 0x80FF0000.toInt()) }
        val out = ImageFixtures.decode(sanitizer.sanitize(ImageFixtures.encode(argb, "png"), ImageFormat.PNG).bytes)
        assertEquals(0x80, out.getRGB(0, 0) ushr 24)
    }

    @Test
    fun `bytes that look like a jpeg but do not decode are rejected`() {
        val fake = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + "this is not an image at all".toByteArray()
        assertThrows<BadRequestException> { sanitizer.sanitize(fake, ImageFormat.JPEG) }
    }

    @Test
    fun `decompression bombs are rejected before decoding pixels`() {
        val big = BufferedImage(5000, 4000, BufferedImage.TYPE_BYTE_GRAY) // 20 MP > limite de 16 MP
        assertThrows<BadRequestException> { sanitizer.sanitize(ImageFixtures.encode(big, "png"), ImageFormat.PNG) }
    }
}
