package com.motionme

import com.motionme.domain.AssetKind
import com.motionme.domain.JobStatus
import com.motionme.domain.JobType
import com.motionme.domain.LedgerKind
import com.motionme.exception.BadRequestException
import com.motionme.exception.NotFoundException
import com.motionme.provider.ProviderStatus
import com.motionme.service.ConsentService
import com.motionme.service.CreateJob
import com.motionme.service.GenerationService
import com.motionme.service.LedgerService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@AutoConfigureMockMvc
class TemplateFlowTest : IntegrationTestBase() {
    @Autowired lateinit var generation: GenerationService
    @Autowired lateinit var ledger: LedgerService
    @Autowired lateinit var consent: ConsentService
    @Autowired lateinit var provider: FakeVideoProvider
    @Autowired lateinit var mvc: MockMvc

    @BeforeEach
    fun reset() {
        provider.failSubmit = false
        provider.status = ProviderStatus.Processing
    }

    private fun template(slug: String = "t-" + UUID.randomUUID().toString().take(8), category: String = "danca", active: Boolean = true): UUID {
        val id = UUID.randomUUID()
        ownerJdbc.sql(
            """INSERT INTO templates (id, slug, title, category, badge, preview_url, reference_storage_key, duration_seconds, rights_basis, active)
               VALUES (:id, :s, 'Titulo', :c, 'TOP', 'https://cdn.example.test/p.mp4', 'templates/secret-key.mp4', 8, 'Producao propria, contrato 001', :a)""",
        ).param("id", id).param("s", slug).param("c", category).param("a", active).update()
        return id
    }

    private fun photo(user: UUID): UUID {
        val id = UUID.randomUUID()
        jdbc.sql(
            """INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256)
               VALUES (:id, :u, :k, :key, 'image/png', 10, :h)""",
        ).param("id", id).param("u", user).param("k", AssetKind.PHOTO.name).param("key", "users/$user/$id.bin")
            .param("h", "0".repeat(64)).update()
        return id
    }

    private fun readyUser(balance: Long = 100): Pair<UUID, UUID> {
        val u = newUser()
        ledger.credit(u, LedgerKind.PURCHASE, balance, "buy-$u")
        consent.accept(u, consent.currentVersion, "127.0.0.1")
        return u to photo(u)
    }

    @Test
    fun `template generation charges once and stores the template, not a reference asset`() {
        val (u, p) = readyUser()
        val t = template()
        val job = generation.create(u, CreateJob(JobType.MOTION_TRANSFER, p, null, t, null, null))
        assertEquals(JobStatus.PROCESSING, job.status)
        assertEquals(t, job.templateId)
        assertEquals(p, job.photoAssetId)
        assertEquals(35, ledger.balance(u))
        val refIsNull = jdbc.sql("SELECT reference_video_asset_id IS NULL FROM generation_jobs WHERE id = :id").param("id", job.id)
            .query { rs, _ -> rs.getBoolean(1) }.single()
        assertTrue(refIsNull)
    }

    @Test
    fun `person swap is only offered on curated templates and keeps the video scenery`() {
        val (u, p) = readyUser(200)
        val plain = template()
        val curated = template()
        ownerJdbc.sql("UPDATE templates SET supports_swap = true WHERE id = :id").param("id", curated).update()
        val ex = assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.PERSON_SWAP, p, null, plain, null, null)) }
        assertEquals("SWAP_NOT_SUPPORTED", ex.code)
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.PERSON_SWAP, p, null, curated, "praia", null)) }
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.PERSON_SWAP, p, null, curated, null, "ola")) }
        assertEquals(200, ledger.balance(u))
        val job = generation.create(u, CreateJob(JobType.PERSON_SWAP, p, null, curated, null, null))
        assertEquals(JobType.PERSON_SWAP, job.type)
        assertEquals(30, job.coinsCharged)
        assertEquals(170, ledger.balance(u))
    }

    @Test
    fun `normal quality costs less than max quality and both are valid motion transfers`() {
        val (u, p) = readyUser(200)
        val t = template()
        val std = generation.create(u, CreateJob(JobType.MOTION_TRANSFER_STD, p, null, t, null, null))
        assertEquals(40, std.coinsCharged)
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.MOTION_TRANSFER_STD, p, null, t, null, "ola")) }
        val pro = generation.create(u, CreateJob(JobType.MOTION_TRANSFER, p, null, t, null, null))
        assertEquals(65, pro.coinsCharged)
        assertEquals(95, ledger.balance(u))
    }

    @Test
    fun `provider failure on a template job refunds`() {
        val (u, p) = readyUser()
        provider.failSubmit = true
        val job = generation.create(u, CreateJob(JobType.MOTION_TRANSFER, p, null, template(), null, null))
        assertEquals(JobStatus.FAILED, job.status)
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `exactly one motion source is required`() {
        val (u, p) = readyUser()
        val video = UUID.randomUUID()
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.MOTION_TRANSFER, p, null, null, null, null)) }
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.MOTION_TRANSFER, p, video, template(), null, null)) }
        assertEquals(100, ledger.balance(u))
    }

    @Test
    fun `inactive or unknown template is 404 and charges nothing`() {
        val (u, p) = readyUser()
        assertThrows<NotFoundException> { generation.create(u, CreateJob(JobType.MOTION_TRANSFER, p, null, template(active = false), null, null)) }
        assertThrows<NotFoundException> { generation.create(u, CreateJob(JobType.MOTION_TRANSFER, p, null, UUID.randomUUID(), null, null)) }
        assertEquals(100, ledger.balance(u))
        assertEquals(0, generation.list(u, 10).size)
    }

    @Test
    fun `public catalog needs no login and never leaks storage key or rights basis`() {
        val slug = "pub-" + UUID.randomUUID().toString().take(8)
        template(slug = slug, category = "pubcat")
        val body = mvc.perform(get("/api/v1/templates").param("category", "pubcat"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].slug").value(slug))
            .andReturn().response.contentAsString
        assertTrue(!body.contains("secret-key") && !body.contains("rights") && !body.contains("referenceStorageKey"), body)
    }

    @Test
    fun `catalog hides inactive and rejects a malformed category`() {
        val slug = "off-" + UUID.randomUUID().toString().take(8)
        template(slug = slug, category = "offcat", active = false)
        mvc.perform(get("/api/v1/templates").param("category", "offcat")).andExpect(status().isOk).andExpect(jsonPath("$").isEmpty)
        mvc.perform(get("/api/v1/templates").param("category", "x'; DROP TABLE templates;--")).andExpect(status().isBadRequest)
        mvc.perform(get("/api/v1/templates").param("limit", "abc")).andExpect(status().isBadRequest)
    }

    @Test
    fun `catalog is read-only for the runtime role and requires a documented rights basis`() {
        assertThrows<Exception> { jdbc.sql("UPDATE templates SET active = false").update() }
        assertThrows<Exception> {
            ownerJdbc.sql(
                """INSERT INTO templates (slug, title, category, preview_url, reference_storage_key, duration_seconds, rights_basis)
                   VALUES ('sem-direitos', 'x', 'danca', 'https://x.test/p.mp4', 'k', 8, 'curto')""",
            ).update()
        }
        assertThrows<Exception> {
            ownerJdbc.sql(
                """INSERT INTO templates (slug, title, category, preview_url, reference_storage_key, duration_seconds, rights_basis)
                   VALUES ('preview-http', 'x', 'danca', 'http://x.test/p.mp4', 'k', 8, 'Producao propria, contrato 001')""",
            ).update()
        }
    }
}
