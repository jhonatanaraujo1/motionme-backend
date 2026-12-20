package com.motionme

import com.motionme.domain.AssetKind
import com.motionme.domain.JobStatus
import com.motionme.domain.JobType
import com.motionme.exception.BadRequestException
import com.motionme.provider.ProviderStatus
import com.motionme.service.ConsentService
import com.motionme.service.CreateJob
import com.motionme.service.GenerationService
import com.motionme.service.LedgerService
import com.motionme.service.TemplateService
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A escolha de pessoa so existe com TRES condicoes (provedor capaz + preco ativo + pessoas no trend). Sem elas o produto
 * e exatamente o de antes: nada e mostrado, nada e aceite, nada e debitado.
 */
class PersonPickTest : IntegrationTestBase() {
    @Autowired lateinit var generation: GenerationService
    @Autowired lateinit var ledger: LedgerService
    @Autowired lateinit var consent: ConsentService
    @Autowired lateinit var templates: TemplateService
    @Autowired lateinit var provider: FakeVideoProvider

    @BeforeEach
    fun reset() {
        provider.failSubmit = false
        provider.personPick = false
        provider.status = ProviderStatus.Processing
        provider.lastRequest = null
        setPrice(false)
    }

    @AfterEach
    fun cleanup() {
        provider.personPick = false
        setPrice(false)
    }

    /** O preco e dinheiro: so o dono do schema o liga (o runtime so le). Aqui simula a decisao do fundador. */
    private fun setPrice(active: Boolean) {
        ownerJdbc.sql("UPDATE job_prices SET active = :a WHERE job_type = 'CHARACTER_REPLACE'").param("a", active).update()
    }

    private fun template(): UUID {
        val id = UUID.randomUUID()
        ownerJdbc.sql(
            """INSERT INTO templates (id, slug, title, category, badge, preview_url, reference_storage_key, duration_seconds, rights_basis, active)
               VALUES (:id, :s, 'Titulo', 'danca', 'TOP', 'https://cdn.example.test/p.mp4', 'templates/secret-key.mp4', 8, 'Producao propria, contrato 001', true)""",
        ).param("id", id).param("s", "pp-" + UUID.randomUUID().toString().take(8)).update()
        return id
    }

    private fun person(template: UUID, position: Int, x: Int = 400, y: Int = 600, seconds: Double = 1.5): UUID {
        val id = UUID.randomUUID()
        ownerJdbc.sql(
            """INSERT INTO template_people (id, template_id, position, label, thumb_path, point_x, point_y, point_seconds)
               VALUES (:id, :t, :p, :l, :th, :x, :y, :s)""",
        ).param("id", id).param("t", template).param("p", position).param("l", "Pessoa $position")
            .param("th", "/pessoas/teste-$position.jpg").param("x", x).param("y", y).param("s", seconds).update()
        return id
    }

    private fun readyUser(balance: Long = 200): Pair<UUID, UUID> {
        val u = newUser()
        fund(u, balance)
        consent.accept(u, consent.currentVersion, "127.0.0.1")
        val photo = UUID.randomUUID().also { id ->
            jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, :k, :key, 'image/png', 10, :h)")
                .param("id", id).param("u", u).param("k", AssetKind.PHOTO.name).param("key", "users/$u/$id.bin").param("h", "0".repeat(64)).update()
        }
        return u to photo
    }

    private fun peopleOf(template: UUID) = templates.list(null, 100).first { it.id == template }.people

    // ---------- desligado por defeito ----------

    @Test
    fun `by default nobody is offered and the api shows no people`() {
        val t = template(); person(t, 1); person(t, 2)
        assertTrue(peopleOf(t).isEmpty())
    }

    @Test
    fun `the price is seeded inactive and the provider alone does not switch the feature on`() {
        provider.personPick = true
        val t = template(); person(t, 1)
        assertTrue(peopleOf(t).isEmpty(), "sem preco ativo (decisao do fundador) nao ha escolha de pessoa")
    }

    @Test
    fun `an active price alone does not switch it on without a capable provider`() {
        setPrice(true)
        val t = template(); person(t, 1)
        assertTrue(peopleOf(t).isEmpty())
    }

    @Test
    fun `with provider and price on the people appear in order, without the secret point`() {
        provider.personPick = true; setPrice(true)
        val t = template(); val a = person(t, 2, 111, 222, 3.0); val b = person(t, 1, 333, 444, 1.0)
        val people = peopleOf(t)
        assertEquals(listOf(b, a), people.map { it.id })
        assertEquals(listOf(1, 2), people.map { it.position })
        assertEquals("/pessoas/teste-1.jpg", people.first().thumbUrl)
        // O ponto (x,y,segundo) e dado interno do fornecedor: a vista nem tem esses campos.
        val json = com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().writeValueAsString(people)
        assertTrue("111" !in json && "222" !in json && "point" !in json, json)
    }

    @Test
    fun `a trend with no people in the database stays as it was even with everything on`() {
        provider.personPick = true; setPrice(true)
        assertTrue(peopleOf(template()).isEmpty())
    }

    // ---------- criar o pedido ----------

    @Test
    fun `creating while the feature is off is refused and nothing is charged`() {
        val (u, p) = readyUser()
        val t = template(); val who = person(t, 1)
        val before = ledger.balance(u)
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, null, null, who)) }
        assertEquals(before, ledger.balance(u))
        assertEquals(null, provider.lastRequest)
    }

    @Test
    fun `a chosen person is sent to the provider with its point and the clip length, and the job is charged at the price`() {
        provider.personPick = true; setPrice(true)
        val (u, p) = readyUser()
        val t = template(); person(t, 1); val who = person(t, 2, 412, 655, 1.03)
        val job = generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, null, null, who))
        assertEquals(JobStatus.PROCESSING, job.status)
        assertEquals(JobType.CHARACTER_REPLACE, job.type)
        assertEquals(200 - 65, ledger.balance(u).toInt())
        val req = assertNotNull(provider.lastRequest)
        assertEquals(JobType.CHARACTER_REPLACE, req.jobType)
        assertEquals(412, req.target?.x); assertEquals(655, req.target?.y); assertEquals(1.03, req.target?.seconds)
        assertEquals(8, req.durationSeconds)
        val stored = jdbc.sql("SELECT target_person_id FROM generation_jobs WHERE id = :id").param("id", job.id).query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        assertEquals(who, stored)
    }

    @Test
    fun `a person from another trend is refused, nothing charged and nothing sent`() {
        provider.personPick = true; setPrice(true)
        val (u, p) = readyUser()
        val mine = template(); val other = template()
        person(mine, 1); val foreign = person(other, 1)
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, mine, null, null, foreign)) }
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, mine, null, null, UUID.randomUUID())) }
        assertEquals(200, ledger.balance(u).toInt())
        assertEquals(null, provider.lastRequest)
    }

    @Test
    fun `character replace needs a trend and a person, and takes no script or scenery`() {
        provider.personPick = true; setPrice(true)
        val (u, p) = readyUser()
        val t = template(); val who = person(t, 1)
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, null, null, null)) }
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, null, null, null, who)) }
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, "uma praia", null, who)) }
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, null, "ola", who)) }
        assertEquals(200, ledger.balance(u).toInt())
    }

    @Test
    fun `other job types may not carry a target person`() {
        provider.personPick = true; setPrice(true)
        val (u, p) = readyUser()
        val t = template(); val who = person(t, 1)
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.MOTION_TRANSFER, p, null, t, null, null, who)) }
        assertEquals(200, ledger.balance(u).toInt())
    }

    @Test
    fun `a provider failure refunds the coins`() {
        provider.personPick = true; setPrice(true); provider.failSubmit = true
        val (u, p) = readyUser()
        val t = template(); val who = person(t, 1)
        runCatching { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, null, null, who)) }
        assertEquals(200, ledger.balance(u).toInt(), "estorno completo")
    }

    @Test
    fun `the database refuses a character replace job without a person and a person on any other job`() {
        val (u, p) = readyUser()
        val t = template(); val who = person(t, 1)
        assertThrows<Exception> {
            jdbc.sql("INSERT INTO generation_jobs (id, user_id, job_type, photo_asset_id, template_id, coins_charged) VALUES (:id, :u, 'CHARACTER_REPLACE', :p, :t, 65)")
                .param("id", UUID.randomUUID()).param("u", u).param("p", p).param("t", t).update()
        }
        assertThrows<Exception> {
            jdbc.sql("INSERT INTO generation_jobs (id, user_id, job_type, photo_asset_id, template_id, coins_charged, target_person_id) VALUES (:id, :u, 'MOTION_TRANSFER', :p, :t, 65, :w)")
                .param("id", UUID.randomUUID()).param("u", u).param("p", p).param("t", t).param("w", who).update()
        }
    }

    @Test
    fun `the app role can read the people but never change them`() {
        val t = template(); val who = person(t, 1)
        assertEquals(1, jdbc.sql("SELECT count(*) FROM template_people WHERE id = :id").param("id", who).query { rs, _ -> rs.getInt(1) }.single())
        assertThrows<Exception> { jdbc.sql("UPDATE template_people SET point_x = 0 WHERE id = :id").param("id", who).update() }
        assertThrows<Exception> { jdbc.sql("DELETE FROM template_people WHERE id = :id").param("id", who).update() }
        assertThrows<Exception> { jdbc.sql("UPDATE job_prices SET active = true WHERE job_type = 'CHARACTER_REPLACE'").update() }
    }
}
