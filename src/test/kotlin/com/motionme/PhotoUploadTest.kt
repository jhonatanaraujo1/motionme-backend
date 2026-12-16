package com.motionme

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.security.MessageDigest
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@AutoConfigureMockMvc
class PhotoUploadTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: MockMvc
    @Autowired lateinit var storage: InMemoryObjectStorage

    private val img = ImageFixtures.halves(64, 32)
    private fun token() = mvc.registerVerifyLogin(mailbox, "ph-${UUID.randomUUID()}@test.local")

    private fun upload(token: String, kind: String, bytes: ByteArray, name: String = "original-name.jpg") =
        mvc.perform(
            multipart("/api/v1/assets").file(MockMultipartFile("file", name, "application/octet-stream", bytes))
                .param("kind", kind).header("Authorization", "Bearer $token"),
        )

    @Test
    fun `uploaded photo reaches storage without exif or gps, and the record matches what was stored`() {
        val dirty = ImageFixtures.jpegWithExif(img, 6, trailing = "TRAILING-PAYLOAD")
        val res = upload(token(), "PHOTO", dirty).andExpect(status().isCreated)
            .andExpect(jsonPath("$.contentType").value("image/jpeg")).andReturn().response.contentAsString
        val id = res.substringAfter("\"id\":\"").substringBefore("\"")
        val key = jdbc.sql("SELECT storage_key FROM assets WHERE id = :id").param("id", UUID.fromString(id)).query { rs, _ -> rs.getString(1) }.single()
        val stored = assertNotNull(storage.objects[key])
        assertFalse(ImageFixtures.contains(stored, ImageFixtures.SECRET), "GPS/EXIF must never be persisted")
        assertFalse(ImageFixtures.contains(stored, "TRAILING-PAYLOAD"))
        assertFalse(key.contains("original-name"), "client filename must be discarded")
        val (size, sha) = jdbc.sql("SELECT size_bytes, sha256 FROM assets WHERE id = :id").param("id", UUID.fromString(id))
            .query { rs, _ -> rs.getLong(1) to rs.getString(2).trim() }.single()
        assertEquals(stored.size.toLong(), size)
        assertEquals(MessageDigest.getInstance("SHA-256").digest(stored).joinToString("") { "%02x".format(it) }, sha)
        assertEquals(32, ImageFixtures.decode(stored).width, "orientation 6 applied: 64x32 becomes 32x64")
    }

    @Test
    fun `png metadata is stripped too`() {
        val res = upload(token(), "PHOTO", ImageFixtures.pngWithText(img), "x.png").andExpect(status().isCreated)
            .andReturn().response.contentAsString
        val id = UUID.fromString(res.substringAfter("\"id\":\"").substringBefore("\""))
        val key = jdbc.sql("SELECT storage_key FROM assets WHERE id = :id").param("id", id).query { rs, _ -> rs.getString(1) }.single()
        assertTrue(key.endsWith(".png"))
        assertFalse(ImageFixtures.contains(assertNotNull(storage.objects[key]), ImageFixtures.SECRET))
    }

    @Test
    fun `webp, undecodable and wrong-kind uploads are rejected and nothing is stored`() {
        val t = token()
        val before = storage.objects.size
        val webp = "RIFF".toByteArray() + byteArrayOf(0, 0, 0, 0) + "WEBPVP8 ".toByteArray() + ByteArray(32)
        upload(t, "PHOTO", webp, "x.webp").andExpect(status().isBadRequest)
        upload(t, "PHOTO", byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + "garbage-not-jpeg".toByteArray()).andExpect(status().isBadRequest)
        upload(t, "REFERENCE_VIDEO", ImageFixtures.encode(img, "png")).andExpect(status().isBadRequest)
        assertEquals(before, storage.objects.size)
    }

    @Test
    fun `fake video bytes are rejected when ffmpeg is present`() {
        org.junit.jupiter.api.Assumptions.assumeTrue(Ffmpeg.available)
        val mp4 = byteArrayOf(0, 0, 0, 24) + "ftypisom".toByteArray() + ByteArray(40) { it.toByte() }
        val before = storage.objects.size
        upload(token(), "REFERENCE_VIDEO", mp4, "dance.mp4").andExpect(status().isBadRequest)
        assertEquals(before, storage.objects.size)
    }

    @Test
    fun `reference video is stored without metadata`() {
        org.junit.jupiter.api.Assumptions.assumeTrue(Ffmpeg.available)
        val dirty = java.nio.file.Files.readAllBytes(Ffmpeg.dirtyVideo(java.nio.file.Files.createTempDirectory("pv"), "mp4"))
        val res = upload(token(), "REFERENCE_VIDEO", dirty, "dance.mp4").andExpect(status().isCreated)
            .andExpect(jsonPath("$.contentType").value("video/mp4")).andReturn().response.contentAsString
        val id = UUID.fromString(res.substringAfter("\"id\":\"").substringBefore("\""))
        val key = jdbc.sql("SELECT storage_key FROM assets WHERE id = :id").param("id", id).query { rs, _ -> rs.getString(1) }.single()
        val stored = assertNotNull(storage.objects[key])
        assertFalse(ImageFixtures.contains(stored, "SECRET-TITLE") || ImageFixtures.contains(stored, "+23.5505"))
    }
}
