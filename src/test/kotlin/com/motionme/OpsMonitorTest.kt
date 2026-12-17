package com.motionme

import com.motionme.service.OpsMonitor
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Alertas operacionais: disparam quando devem, nao repetem dentro do cooldown e nao levam dados pessoais. */
class OpsMonitorTest : IntegrationTestBase() {
    @Autowired lateinit var monitor: OpsMonitor

    @BeforeEach
    fun clean() {
        // O runtime nao apaga (privilegio minimo): limpa-se como role dona, so no teste.
        ownerJdbc.sql("DELETE FROM ops_alerts").update()
    }

    private fun job(user: UUID, status: String, updatedMinutesAgo: Int): UUID {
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
        if (status == "FAILED") jdbc.sql("UPDATE generation_jobs SET status = 'FAILED', failure_reason = 'x' WHERE id = :id").param("id", id).update()
        jdbc.sql("UPDATE generation_jobs SET updated_at = now() - make_interval(mins => :m) WHERE id = :id").param("m", updatedMinutesAgo).param("id", id).update()
        return id
    }

    @Test
    fun `stuck job raises one alert email and does not repeat inside the cooldown`() {
        val before = mailbox.mailsTo("ops@test.local").size
        job(newUser(), "PROCESSING", 25)
        assertTrue(monitor.check().contains("jobs_stuck"))
        val mail = mailbox.awaitMail("ops@test.local", before)
        assertNotNull(mail)
        assertTrue(mail.subject.contains("a processar"))
        assertTrue(!monitor.check().contains("jobs_stuck"), "segundo ciclo dentro do cooldown nao repete")
    }

    @Test
    fun `high failure rate raises an alert`() {
        val u = newUser()
        repeat(4) { job(u, "FAILED", 5) }
        job(u, "FAILED", 5)
        repeat(1) { jdbc.sql("UPDATE generation_jobs SET status='SUCCEEDED', result_url='https://a.fal.media/x.mp4' WHERE id = :id").param("id", job(u, "PROCESSING", 5)).update() }
        assertTrue(monitor.check().contains("failure_rate"))
    }

    @Test
    fun `alert emails carry no personal data`() {
        val before = mailbox.mailsTo("ops@test.local").size
        val u = newUser()
        job(u, "PROCESSING", 40)
        monitor.check()
        val mail = mailbox.awaitMail("ops@test.local", before)
        assertNotNull(mail)
        assertTrue(!mail.text.contains("@test.local") && !mail.text.contains(u.toString()))
    }

    @Test
    fun `quiet system raises nothing`() {
        ownerJdbc.sql("UPDATE generation_jobs SET status = 'FAILED', failure_reason = 'account_deleted' WHERE status = 'PROCESSING'").update()
        assertEquals(emptyList(), monitor.check().filter { it == "jobs_stuck" })
    }
}
