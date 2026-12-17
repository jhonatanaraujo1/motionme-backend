package com.motionme

import com.motionme.service.GenerationService
import com.motionme.service.ReadyNotifier
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Email "video pronto": uma vez por job, respeita a opcao de desativar e nunca vaza conteudo. */
class ReadyNotifierTest : IntegrationTestBase() {
    @Autowired lateinit var notifier: ReadyNotifier
    @Autowired lateinit var generation: GenerationService

    private fun processingJob(user: UUID): UUID {
        val photo = UUID.randomUUID().also {
            jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, 'PHOTO', :k, 'image/png', 10, :h)")
                .param("id", it).param("u", user).param("k", "users/$user/$it.bin").param("h", "0".repeat(64)).update()
        }
        val video = UUID.randomUUID().also {
            jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, 'REFERENCE_VIDEO', :k, 'video/mp4', 10, :h)")
                .param("id", it).param("u", user).param("k", "users/$user/$it.bin").param("h", "0".repeat(64)).update()
        }
        val job = UUID.randomUUID()
        jdbc.sql(
            """INSERT INTO generation_jobs (id, user_id, job_type, status, photo_asset_id, reference_video_asset_id, coins_charged, provider, provider_job_id)
               VALUES (:id, :u, 'MOTION_TRANSFER', 'PROCESSING', :p, :v, 65, 'fake', 'x')""",
        ).param("id", job).param("u", user).param("p", photo).param("v", video).update()
        return job
    }

    private fun emailOf(user: UUID) = jdbc.sql("SELECT email FROM users WHERE id = :id").param("id", user).query { rs, _ -> rs.getString(1) }.single()

    @Test
    fun `user gets exactly one email when the video is ready`() {
        val u = newUser()
        val job = processingJob(u)
        generation.markSucceeded(job, "https://v3.fal.media/files/a.mp4")
        notifier.notifyReady()
        notifier.notifyReady() // segundo ciclo/replica: nao repete
        val mail = mailbox.awaitMail(emailOf(u))
        assertNotNull(mail)
        assertTrue(mail.subject.contains("pronto"))
        assertTrue(mail.text.contains("/videos"))
        assertTrue(!mail.text.contains("fal.media"), "o email nao pode conter o link do resultado")
        Thread.sleep(200)
        assertEquals(1, mailbox.mailsTo(emailOf(u)).size)
    }

    @Test
    fun `user who opted out gets nothing and the job is not re-evaluated`() {
        val u = newUser()
        jdbc.sql("UPDATE users SET notify_ready = false WHERE id = :id").param("id", u).update()
        val job = processingJob(u)
        generation.markSucceeded(job, "https://v3.fal.media/files/b.mp4")
        notifier.notifyReady()
        Thread.sleep(300)
        assertEquals(0, mailbox.mailsTo(emailOf(u)).size)
        val marked = jdbc.sql("SELECT ready_notified_at FROM generation_jobs WHERE id = :id").param("id", job)
            .query { rs, _ -> java.util.Optional.ofNullable(rs.getTimestamp(1)) }.single().orElse(null)
        assertNotNull(marked)
    }

    @Test
    fun `failed jobs never send a ready email`() {
        val u = newUser()
        val job = processingJob(u)
        jdbc.sql("UPDATE generation_jobs SET status = 'FAILED', failure_reason = 'x' WHERE id = :id").param("id", job).update()
        notifier.notifyReady()
        Thread.sleep(300)
        assertEquals(0, mailbox.mailsTo(emailOf(u)).size)
        assertNull(jdbc.sql("SELECT ready_notified_at FROM generation_jobs WHERE id = :id").param("id", job)
            .query { rs, _ -> java.util.Optional.ofNullable(rs.getTimestamp(1)) }.single().orElse(null))
    }
}
