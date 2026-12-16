package com.motionme

import com.motionme.storage.ObjectStorage
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.CRC32
import javax.imageio.ImageIO

/** Storage em memoria: permite inspecionar EXATAMENTE os bytes que seriam persistidos/enviados ao provedor. */
class InMemoryObjectStorage : ObjectStorage {
    val objects = ConcurrentHashMap<String, ByteArray>()
    override fun put(key: String, contentType: String, input: InputStream, length: Long) {
        objects[key] = input.readAllBytes()
    }
    override fun presignGet(key: String, ttl: Duration, downloadName: String?) = "memory://$key"
    override fun download(key: String, sink: java.nio.file.Path) { java.nio.file.Files.write(sink, objects[key] ?: throw java.io.FileNotFoundException(key)) }
    override fun delete(key: String) { objects.remove(key) }
    override fun ping() = Unit
}

object ImageFixtures {
    const val SECRET = "SECRET-GPS-LAT-12.345-LON-67.890"

    /** Metade esquerda vermelha, direita azul: da para ver rotacao. */
    fun halves(w: Int, h: Int): BufferedImage = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).also { img ->
        for (y in 0 until h) for (x in 0 until w) img.setRGB(x, y, if (x < w / 2) 0xFF0000 else 0x0000FF)
    }

    fun encode(img: BufferedImage, format: String): ByteArray = ByteArrayOutputStream().also { ImageIO.write(img, format, it) }.toByteArray()

    /** JPEG com APP1 EXIF (orientacao + "segredo" no segmento) e lixo apos o EOI. */
    fun jpegWithExif(img: BufferedImage, orientation: Int, trailing: String = ""): ByteArray {
        val jpeg = encode(img, "jpg")
        val tiff = ByteArrayOutputStream().apply {
            write(byteArrayOf('M'.code.toByte(), 'M'.code.toByte(), 0, 0x2A, 0, 0, 0, 8)) // header BE, IFD0 em 8
            write(byteArrayOf(0, 1)) // 1 entrada
            write(byteArrayOf(0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, orientation.toByte(), 0, 0)) // tag 0x0112 SHORT
            write(byteArrayOf(0, 0, 0, 0)) // proximo IFD = nenhum
            write(SECRET.toByteArray())
        }.toByteArray()
        val payload = "Exif\u0000\u0000".toByteArray(Charsets.ISO_8859_1) + tiff
        val len = payload.size + 2
        val segment = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (len shr 8).toByte(), len.toByte()) + payload
        return jpeg.copyOfRange(0, 2) + segment + jpeg.copyOfRange(2, jpeg.size) + trailing.toByteArray()
    }

    /** PNG com chunk tEXt contendo o segredo, inserido logo apos o IHDR. */
    fun pngWithText(img: BufferedImage): ByteArray {
        val png = encode(img, "png")
        val data = "Comment\u0000$SECRET".toByteArray(Charsets.ISO_8859_1)
        val type = "tEXt".toByteArray()
        val crc = CRC32().also { it.update(type); it.update(data) }.value
        val chunk = ByteArrayOutputStream().apply {
            write(byteArrayOf((data.size shr 24).toByte(), (data.size shr 16).toByte(), (data.size shr 8).toByte(), data.size.toByte()))
            write(type); write(data)
            write(byteArrayOf((crc shr 24).toByte(), (crc shr 16).toByte(), (crc shr 8).toByte(), crc.toByte()))
        }.toByteArray()
        val afterIhdr = 8 + 25
        return png.copyOfRange(0, afterIhdr) + chunk + png.copyOfRange(afterIhdr, png.size)
    }

    fun contains(haystack: ByteArray, needle: String) = String(haystack, Charsets.ISO_8859_1).contains(needle)
    fun decode(bytes: ByteArray): BufferedImage = ImageIO.read(ByteArrayInputStream(bytes))
}
