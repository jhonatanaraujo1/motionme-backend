package com.motionme.service

import com.motionme.config.AppProperties
import com.motionme.domain.AssetKind
import com.motionme.exception.BadRequestException
import com.motionme.exception.PayloadTooLargeException
import com.motionme.exception.TooManyRequestsException
import com.motionme.media.ImageFormat
import com.motionme.media.ImageSanitizer
import com.motionme.media.VideoFormat
import com.motionme.media.VideoSanitizer
import com.motionme.storage.ObjectStorage
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.file.Files
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.UUID

data class AssetView(val id: UUID, val kind: AssetKind, val contentType: String, val sizeBytes: Long)

@Service
class AssetService(
    private val jdbc: JdbcClient,
    private val storage: ObjectStorage,
    private val props: AppProperties,
    private val images: ImageSanitizer,
    private val videos: VideoSanitizer,
) {
    private enum class Detected(val contentType: String, val ext: String, val isImage: Boolean) {
        JPEG("image/jpeg", "jpg", true),
        PNG("image/png", "png", true),
        WEBP("image/webp", "webp", true),
        MOV("video/quicktime", "mov", false),
        MP4("video/mp4", "mp4", false),
    }

    /**
     * Valida pelo CONTEUDO (magic bytes), nunca pelo Content-Type/nome do cliente. O nome original e descartado e a
     * chave no storage e gerada pelo servidor. FOTOS sao re-codificadas (sem EXIF/GPS) ANTES de ir ao storage: o
     * original com metadados nunca e persistido nem enviado ao provedor.
     */
    fun upload(userId: UUID, kind: AssetKind, file: MultipartFile): AssetView {
        val size = file.size
        if (size <= 0) throw BadRequestException("Empty file")
        val max = if (kind == AssetKind.PHOTO) props.upload.maxPhotoBytes else props.upload.maxVideoBytes
        if (size > max) throw PayloadTooLargeException("Max size for $kind is ${max / 1_048_576} MB")

        // SEC-09: quota por utilizador (custo de storage/ffmpeg); apagar ficheiros antigos liberta espaco.
        val perDay = jdbc.sql("SELECT count(*) FROM assets WHERE user_id = :u AND created_at > now() - interval '24 hours'")
            .param("u", userId).query(Long::class.java).single()
        val stored = jdbc.sql("SELECT count(*) FROM assets WHERE user_id = :u AND purged_at IS NULL")
            .param("u", userId).query(Long::class.java).single()
        if (perDay >= props.upload.maxPerDay || stored >= props.upload.maxStored) {
            throw TooManyRequestsException("Upload limit reached, try again later")
        }

        val head = file.inputStream.use { it.readNBytes(16) }
        val detected = detect(head) ?: throw BadRequestException("Unsupported file type", "UNSUPPORTED_FILE_TYPE")
        if ((kind == AssetKind.PHOTO) != detected.isImage) throw BadRequestException("File content does not match kind $kind")

        val id = UUID.randomUUID()
        return when (detected) {
            Detected.JPEG, Detected.PNG -> {
                val format = if (detected == Detected.JPEG) ImageFormat.JPEG else ImageFormat.PNG
                val clean = images.sanitize(file.bytes, format)
                store(userId, id, kind, clean.format.contentType, clean.format.ext, ByteArrayInputStream(clean.bytes), clean.bytes.size.toLong(), sha256(clean.bytes))
            }
            Detected.WEBP -> throw BadRequestException("WebP photos are not supported yet: send JPEG or PNG", "UNSUPPORTED_FILE_TYPE")
            else -> {
                val format = if (detected == Detected.MOV) VideoFormat.MOV else VideoFormat.MP4
                val spool = Files.createTempFile("mm-upload-", ".bin")
                try {
                    file.transferTo(spool)
                    videos.sanitize(spool, format, max).use { clean ->
                        val digest = MessageDigest.getInstance("SHA-256")
                        DigestInputStream(Files.newInputStream(clean.file), digest).use { input ->
                            store(userId, id, kind, format.contentType, format.ext, input, clean.size) { digest.digest().hex() }
                        }
                    }
                } finally {
                    Files.deleteIfExists(spool)
                }
            }
        }
    }

    private fun store(userId: UUID, id: UUID, kind: AssetKind, contentType: String, ext: String, input: InputStream, size: Long, sha: String): AssetView =
        store(userId, id, kind, contentType, ext, input, size) { sha }

    private fun store(
        userId: UUID, id: UUID, kind: AssetKind, contentType: String, ext: String,
        input: InputStream, size: Long, sha: () -> String,
    ): AssetView {
        val key = "users/$userId/$id.$ext"
        storage.put(key, contentType, input, size)
        jdbc.sql(
            """INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256)
               VALUES (:id, :u, :k, :key, :ct, :s, :h)""",
        ).param("id", id).param("u", userId).param("k", kind.name).param("key", key)
            .param("ct", contentType).param("s", size).param("h", sha()).update()
        return AssetView(id, kind, contentType, size)
    }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).hex()
    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    private fun detect(h: ByteArray): Detected? {
        val n = h.size
        fun at(i: Int) = if (i < n) h[i].toInt() and 0xFF else -1
        fun ascii(from: Int, s: String) = s.indices.all { at(from + it) == s[it].code }
        return when {
            at(0) == 0xFF && at(1) == 0xD8 && at(2) == 0xFF -> Detected.JPEG
            at(0) == 0x89 && ascii(1, "PNG") -> Detected.PNG
            ascii(0, "RIFF") && ascii(8, "WEBP") -> Detected.WEBP
            ascii(4, "ftyp") && ascii(8, "qt") -> Detected.MOV
            ascii(4, "ftyp") -> Detected.MP4
            else -> null
        }
    }
}
