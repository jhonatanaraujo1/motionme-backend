package com.motionme

import com.motionme.config.AppProperties
import com.motionme.domain.AssetKind
import com.motionme.domain.JobType
import com.motionme.provider.ProviderStatus
import com.motionme.service.ConsentService
import com.motionme.service.CreateJob
import com.motionme.service.GenerationService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean
import org.springframework.core.io.ClassPathResource
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** ADR-053: quem paga recebe o video limpo; so a previa gratis leva a marca MotionMe. */
class WatermarkDefaultTest {
    @Test
    fun `out of the box only the free preview is marked`() {
        val yml = YamlPropertiesFactoryBean().apply { setResources(ClassPathResource("application.yml")) }.getObject()!!
        assertEquals("\${WATERMARK_MODE:PREVIEW}", yml.getProperty("app.watermark.mode"))
        assertEquals(AppProperties.Watermark.Mode.PREVIEW, AppProperties.Watermark().mode)
    }
}

/** Usa a mesma politica da producao (application-test.yml), sem abrir outro contexto Spring. */
class WatermarkPolicyTest : IntegrationTestBase() {
    @Autowired lateinit var generation: GenerationService
    @Autowired lateinit var consent: ConsentService
    @Autowired lateinit var provider: FakeVideoProvider

    @BeforeEach
    fun reset() {
        provider.failSubmit = false
        provider.status = ProviderStatus.Processing
        ownerJdbc.sql("DELETE FROM generation_jobs WHERE is_preview").update()
    }

    private fun readyUser(): UUID = newUser().also { consent.accept(it, consent.currentVersion, "127.0.0.1") }

    private fun asset(user: UUID, kind: AssetKind, type: String): UUID = UUID.randomUUID().also { id ->
        jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, :k, :key, :ct, 10, :h)")
            .param("id", id).param("u", user).param("k", kind.name).param("key", "users/$user/$id.bin").param("ct", type).param("h", "0".repeat(64)).update()
    }

    private fun marked(job: UUID) =
        jdbc.sql("SELECT watermark FROM generation_jobs WHERE id = :id").param("id", job).query { rs, _ -> rs.getBoolean(1) }.single()

    @Test
    fun `a paid video is created without the mark`() {
        val u = readyUser()
        fund(u, 200)
        val job = generation.create(
            u, CreateJob(JobType.MOTION_TRANSFER, asset(u, AssetKind.PHOTO, "image/png"), asset(u, AssetKind.REFERENCE_VIDEO, "video/mp4"), null, null, null),
        )
        assertTrue(job.coinsCharged > 0, "este teste e sobre o video PAGO")
        assertFalse(marked(job.id))
    }

    @Test
    fun `the free preview keeps the mark`() {
        val u = readyUser()
        val tpl = UUID.randomUUID()
        ownerJdbc.sql(
            """INSERT INTO templates (id, slug, title, category, badge, preview_url, reference_storage_key, duration_seconds, rights_basis, active, supports_swap)
               VALUES (:id, :s, 'T', 'danca', 'TOP', 'https://cdn.example.test/p.mp4', 'templates/k.mp4', 8, 'Producao propria', true, true)""",
        ).param("id", tpl).param("s", "wm-" + tpl.toString().take(8)).update()
        val job = generation.createPreview(u, Ips.next(), asset(u, AssetKind.PHOTO, "image/png"), tpl)
        assertEquals(0, job.coinsCharged)
        assertTrue(marked(job.id))
    }
}
