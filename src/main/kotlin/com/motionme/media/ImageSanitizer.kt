package com.motionme.media

import com.motionme.exception.BadRequestException
import com.motionme.exception.TooManyRequestsException
import org.springframework.stereotype.Component
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

enum class ImageFormat(val contentType: String, val ext: String) {
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
}

class SanitizedImage(val bytes: ByteArray, val format: ImageFormat)

/**
 * Remove TODOS os metadados da foto (EXIF/GPS, XMP, IPTC, comentarios, chunks de texto, miniatura embutida) por
 * RE-CODIFICACAO: decodifica os pixels e grava uma imagem nova so com pixels. Whitelist por construcao: nada que nao
 * seja pixel sobrevive. Efeitos colaterais desejados:
 *  - a orientacao EXIF e APLICADA aos pixels antes de descartar (foto de celular nao fica deitada);
 *  - perfis de cor sao convertidos para sRGB (aparencia mantida, sem ICC embutido);
 *  - lixo anexado apos o fim da imagem (polyglots) e descartado, e arquivo que nao decodifica e rejeitado.
 * Sem Graphics2D (nao carrega fontes/AWT, que quebram em JRE Alpine): conversao por getRGB/setRGB.
 * Fora de escopo: WebP (ImageIO nao decodifica) e metadados de VIDEO.
 */
@Component
class ImageSanitizer {
    companion object {
        /** Limite de pixels decodificados (anti decompression bomb): 16 MP = ~64 MB por buffer ARGB. */
        const val MAX_PIXELS = 16_000_000L
        private const val JPEG_QUALITY = 0.92f
    }

    // Decodificar e caro em memoria: no maximo 2 em paralelo.
    private val permits = Semaphore(2)

    fun sanitize(raw: ByteArray, format: ImageFormat): SanitizedImage {
        if (!permits.tryAcquire(10, TimeUnit.SECONDS)) throw TooManyRequestsException("Image processing is busy, try again")
        try {
            val orientation = if (format == ImageFormat.JPEG) ExifOrientation.read(raw) else 1
            val decoded = decode(raw)
            val oriented = orient(decoded, orientation, keepAlpha = format == ImageFormat.PNG && decoded.colorModel.hasAlpha())
            return SanitizedImage(encode(oriented, format), format)
        } catch (e: BadRequestException) {
            throw e
        } catch (e: Exception) {
            throw BadRequestException("Invalid or unsupported image", "INVALID_IMAGE")
        } finally {
            permits.release()
        }
    }

    private fun decode(raw: ByteArray): BufferedImage {
        ImageIO.createImageInputStream(ByteArrayInputStream(raw)).use { input ->
            val readers = ImageIO.getImageReaders(input)
            if (!readers.hasNext()) throw BadRequestException("Invalid or unsupported image", "INVALID_IMAGE")
            val reader = readers.next()
            try {
                reader.input = input
                val w = reader.getWidth(0)
                val h = reader.getHeight(0)
                if (w <= 0 || h <= 0 || w.toLong() * h > MAX_PIXELS) throw BadRequestException("Image dimensions not allowed")
                return reader.read(0)
            } finally {
                reader.dispose()
            }
        }
    }

    /** Copia pixel a pixel para uma imagem nova aplicando a orientacao EXIF (1..8). */
    private fun orient(src: BufferedImage, orientation: Int, keepAlpha: Boolean): BufferedImage {
        val w = src.width
        val h = src.height
        val swap = orientation in 5..8
        val out = BufferedImage(if (swap) h else w, if (swap) w else h, if (keepAlpha) BufferedImage.TYPE_INT_ARGB else BufferedImage.TYPE_INT_RGB)
        val row = IntArray(w)
        for (y in 0 until h) {
            src.getRGB(0, y, w, 1, row, 0, w)
            for (x in 0 until w) {
                var argb = row[x]
                if (!keepAlpha) argb = argb or (0xFF shl 24)
                when (orientation) {
                    2 -> out.setRGB(w - 1 - x, y, argb)
                    3 -> out.setRGB(w - 1 - x, h - 1 - y, argb)
                    4 -> out.setRGB(x, h - 1 - y, argb)
                    5 -> out.setRGB(y, x, argb)
                    6 -> out.setRGB(h - 1 - y, x, argb)
                    7 -> out.setRGB(h - 1 - y, w - 1 - x, argb)
                    8 -> out.setRGB(y, w - 1 - x, argb)
                    else -> out.setRGB(x, y, argb)
                }
            }
        }
        return out
    }

    private fun encode(img: BufferedImage, format: ImageFormat): ByteArray {
        val baos = ByteArrayOutputStream()
        when (format) {
            ImageFormat.PNG -> check(ImageIO.write(img, "png", baos)) { "no PNG writer" }
            ImageFormat.JPEG -> {
                val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
                try {
                    val param = writer.defaultWriteParam.apply {
                        compressionMode = ImageWriteParam.MODE_EXPLICIT
                        compressionQuality = JPEG_QUALITY
                    }
                    ImageIO.createImageOutputStream(baos).use { out ->
                        writer.output = out
                        // metadata = null: so o cabecalho JFIF minimo, nunca EXIF/XMP.
                        writer.write(null, IIOImage(img, null, null), param)
                    }
                } finally {
                    writer.dispose()
                }
            }
        }
        return baos.toByteArray()
    }
}
