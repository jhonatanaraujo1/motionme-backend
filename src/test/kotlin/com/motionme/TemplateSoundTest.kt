package com.motionme

import com.motionme.domain.AssetKind
import com.motionme.domain.JobType
import com.motionme.provider.ProviderStatus
import com.motionme.service.ConsentService
import com.motionme.service.CreateJob
import com.motionme.service.GenerationService
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Som do resultado: so um template curado E explicitamente aprovado (keeps_original_sound) o mantem. Desligado por defeito,
 * e o video de referencia do proprio utilizador nunca o mantem (musica de terceiros). Verifica o pedido que SEGUIRIA para o
 * provedor, com o provedor falso: nao toca no fal, nao gasta nada.
 */
class TemplateSoundTest : IntegrationTestBase() {
    @Autowired lateinit var generation: GenerationService
    @Autowired lateinit var consent: ConsentService
    @Autowired lateinit var provider: FakeVideoProvider

    @BeforeEach
    fun reset() {
        provider.failSubmit = false
        provider.status = ProviderStatus.Processing
        provider.lastRequest = null
        ownerJdbc.sql("DELETE FROM generation_jobs WHERE is_preview").update()
    }

    private fun template(keepsSound: Boolean? = null, swap: Boolean = true): UUID {
        val id = UUID.randomUUID()
        val sound = if (keepsSound == null) "" else ", keeps_original_sound"
        val soundVal = if (keepsSound == null) "" else ", :snd"
        val stmt = ownerJdbc.sql(
            """INSERT INTO templates (id, slug, title, category, badge, preview_url, reference_storage_key, duration_seconds, rights_basis, active, supports_swap$sound)
               VALUES (:id, :s, 'T', 'danca', 'TOP', 'https://cdn.example.test/p.mp4', 'templates/k.mp4', 8, 'Geracao propria Higgsfield, teste', true, :sw$soundVal)""",
        ).param("id", id).param("s", "snd-" + id.toString().take(8)).param("sw", swap)
        if (keepsSound != null) stmt.param("snd", keepsSound)
        stmt.update()
        return id
    }

    private fun asset(user: UUID, kind: AssetKind): UUID {
        val id = UUID.randomUUID()
        jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, :k, :key, 'image/png', 10, :h)")
            .param("id", id).param("u", user).param("k", kind.name).param("key", "users/$user/$id.bin").param("h", "0".repeat(64)).update()
        return id
    }

    private fun readyUser(coins: Long = 500): UUID {
        val u = newUser()
        fund(u, coins)
        consent.accept(u, consent.currentVersion, "127.0.0.1")
        return u
    }

    private fun lastSound(): Boolean = assertNotNull(provider.lastRequest, "o provedor nao recebeu pedido").keepOriginalSound

    @Test
    fun `a new template keeps no sound by default`() {
        val u = readyUser()
        val t = template()
        generation.create(u, CreateJob(JobType.MOTION_TRANSFER, asset(u, AssetKind.PHOTO), null, t, null, null))
        assertEquals(false, lastSound())
        val flag = ownerJdbc.sql("SELECT keeps_original_sound FROM templates WHERE id = :id").param("id", t).query { rs, _ -> rs.getBoolean(1) }.single()
        assertEquals(false, flag)
    }

    @Test
    fun `an approved template keeps the sound in every job type`() {
        val u = readyUser()
        val photo = asset(u, AssetKind.PHOTO)
        val t = template(keepsSound = true)
        generation.create(u, CreateJob(JobType.MOTION_TRANSFER, photo, null, t, null, null))
        assertEquals(true, lastSound())
        provider.lastRequest = null
        generation.create(u, CreateJob(JobType.MOTION_TRANSFER_STD, photo, null, t, null, null))
        assertEquals(true, lastSound())
        provider.lastRequest = null
        generation.create(u, CreateJob(JobType.MOTION_TRANSFER_SCRIPT, photo, null, t, null, "ola"))
        assertEquals(true, lastSound())
        provider.lastRequest = null
        generation.create(u, CreateJob(JobType.PERSON_SWAP, photo, null, t, null, null))
        assertEquals(true, lastSound())
    }

    @Test
    fun `a template explicitly set to silent stays silent`() {
        val u = readyUser()
        generation.create(u, CreateJob(JobType.PERSON_SWAP, asset(u, AssetKind.PHOTO), null, template(keepsSound = false), null, null))
        assertEquals(false, lastSound())
    }

    @Test
    fun `the user's own reference video never keeps its sound`() {
        val u = readyUser()
        val photo = asset(u, AssetKind.PHOTO)
        val ref = asset(u, AssetKind.REFERENCE_VIDEO)
        generation.create(u, CreateJob(JobType.MOTION_TRANSFER, photo, ref, null, null, null))
        assertEquals(false, lastSound())
    }

    @Test
    fun `the free preview follows the template flag`() {
        val withSound = template(keepsSound = true)
        val silent = template(keepsSound = false)

        val u1 = newUser().also { consent.accept(it, consent.currentVersion, "127.0.0.1") }
        generation.createPreview(u1, Ips.next(), asset(u1, AssetKind.PHOTO), withSound)
        assertEquals(true, lastSound())

        provider.lastRequest = null
        val u2 = newUser().also { consent.accept(it, consent.currentVersion, "127.0.0.1") }
        generation.createPreview(u2, Ips.next(), asset(u2, AssetKind.PHOTO), silent)
        assertEquals(false, lastSound())
    }
}
