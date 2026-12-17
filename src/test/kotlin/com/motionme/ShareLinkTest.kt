package com.motionme

import com.motionme.exception.NotFoundException
import com.motionme.service.ShareService
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Partilha por link: privada, revogavel, so com o hash na base e sem dados pessoais na resposta publica. */
@AutoConfigureMockMvc
class ShareLinkTest : IntegrationTestBase() {
    @Autowired lateinit var share: ShareService
    @Autowired lateinit var mvc: MockMvc

    private fun readyJob(user: UUID, status: String = "SUCCEEDED", withKey: Boolean = true): UUID {
        val photo = UUID.randomUUID().also {
            jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, 'PHOTO', :k, 'image/png', 10, :h)")
                .param("id", it).param("u", user).param("k", "users/$user/$it.bin").param("h", "0".repeat(64)).update()
        }
        val video = UUID.randomUUID().also {
            jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, 'REFERENCE_VIDEO', :k, 'video/mp4', 10, :h)")
                .param("id", it).param("u", user).param("k", "users/$user/$it.bin").param("h", "0".repeat(64)).update()
        }
        val id = UUID.randomUUID()
        jdbc.sql(
            """INSERT INTO generation_jobs (id, user_id, job_type, status, photo_asset_id, reference_video_asset_id, coins_charged, provider, provider_job_id)
               VALUES (:id, :u, 'MOTION_TRANSFER', 'PROCESSING', :p, :v, 65, 'fake', 'x')""",
        ).param("id", id).param("u", user).param("p", photo).param("v", video).update()
        if (status == "SUCCEEDED") jdbc.sql("UPDATE generation_jobs SET status='SUCCEEDED', result_url='https://a.fal.media/x.mp4', expires_at = now() + interval '30 days' WHERE id = :id").param("id", id).update()
        if (withKey) jdbc.sql("UPDATE generation_jobs SET result_key = :k WHERE id = :id").param("k", "results/$user/$id/original.mp4").param("id", id).update()
        return id
    }

    @Test
    fun `owner creates a link and anyone with it can watch, with no personal data`() {
        val u = newUser(); val job = readyJob(u)
        val link = share.create(u, job)
        val video = share.open(link.token, Ips.next())
        assertTrue(video.videoUrl.isNotBlank())
        mvc.perform(get("/api/v1/public/share/${link.token}")).andExpect(status().isOk).andExpect(jsonPath("$.videoUrl").exists())
            .andExpect(jsonPath("$.userId").doesNotExist()).andExpect(jsonPath("$.email").doesNotExist())
    }

    @Test
    fun `only the hash is stored, never the token`() {
        val u = newUser(); val job = readyJob(u)
        val link = share.create(u, job)
        val stored = jdbc.sql("SELECT share_hash FROM generation_jobs WHERE id = :id").param("id", job).query { rs, _ -> rs.getString(1) }.single()
        assertNotEquals(link.token, stored)
        assertEquals(64, stored.trim().length)
    }

    @Test
    fun `someone else cannot create a link for my video`() {
        val owner = newUser(); val other = newUser(); val job = readyJob(owner)
        assertThrows<NotFoundException> { share.create(other, job) }
    }

    @Test
    fun `a video that is not ready cannot be shared`() {
        val u = newUser()
        assertThrows<NotFoundException> { share.create(u, readyJob(u, status = "PROCESSING", withKey = false)) }
        assertThrows<NotFoundException> { share.create(u, readyJob(u, withKey = false)) }
    }

    @Test
    fun `revoking and rotating kill the old link`() {
        val u = newUser(); val job = readyJob(u)
        val first = share.create(u, job)
        val second = share.create(u, job)
        assertThrows<NotFoundException> { share.open(first.token, Ips.next()) }
        share.open(second.token, Ips.next())
        share.revoke(u, job)
        assertThrows<NotFoundException> { share.open(second.token, Ips.next()) }
    }

    @Test
    fun `expired, purged or deleted-account videos answer 404 like a bad token`() {
        val u = newUser(); val job = readyJob(u)
        val link = share.create(u, job)
        jdbc.sql("UPDATE generation_jobs SET expires_at = now() - interval '1 minute' WHERE id = :id").param("id", job).update()
        assertThrows<NotFoundException> { share.open(link.token, Ips.next()) }
        val u2 = newUser(); val job2 = readyJob(u2); val l2 = share.create(u2, job2)
        jdbc.sql("UPDATE users SET deleted_at = now() WHERE id = :id").param("id", u2).update()
        assertThrows<NotFoundException> { share.open(l2.token, Ips.next()) }
        assertThrows<NotFoundException> { share.open("x".repeat(43), Ips.next()) }
        assertThrows<NotFoundException> { share.open("../etc/passwd", Ips.next()) }
    }

    @Test
    fun `creating a link over HTTP needs a login, the public read does not`() {
        mvc.perform(post("/api/v1/generations/${UUID.randomUUID()}/share")).andExpect(status().is4xxClientError)
        mvc.perform(get("/api/v1/public/share/" + "a".repeat(43))).andExpect(status().isNotFound)
    }
}
