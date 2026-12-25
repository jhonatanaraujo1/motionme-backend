package com.motionme

import com.motionme.domain.AssetKind
import com.motionme.domain.JobStatus
import com.motionme.domain.JobType
import com.motionme.exception.BadRequestException
import com.motionme.provider.ProviderStatus
import com.motionme.service.ConsentService
import com.motionme.service.CreateJob
import com.motionme.service.PersonPhoto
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
    @Autowired lateinit var worker: com.motionme.service.JobWorker

    @BeforeEach
    fun reset() {
        provider.maxPeople = 4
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

    /** [sound] = o som original esta aprovado (V24/V31): so entao a escolha de pessoa e oferecida (nenhum motor tem interruptor de som). */
    private fun template(sound: Boolean = true, seconds: Int = 8): UUID {
        val id = UUID.randomUUID()
        ownerJdbc.sql(
            """INSERT INTO templates (id, slug, title, category, badge, preview_url, reference_storage_key, duration_seconds, rights_basis, active, keeps_original_sound)
               VALUES (:id, :s, 'Titulo', 'danca', 'TOP', 'https://cdn.example.test/p.mp4', 'templates/secret-key.mp4', :sec, 'Producao propria, contrato 001', true, :snd)""",
        ).param("id", id).param("s", "pp-" + UUID.randomUUID().toString().take(8)).param("snd", sound).param("sec", seconds).update()
        return id
    }

    private fun person(template: UUID, position: Int, x: Int = 400, y: Int = 600, seconds: Double = 1.5, promptEn: String? = null): UUID {
        val id = UUID.randomUUID()
        ownerJdbc.sql(
            """INSERT INTO template_people (id, template_id, position, label, thumb_path, point_x, point_y, point_seconds, prompt_en)
               VALUES (:id, :t, :p, :l, :th, :x, :y, :s, :pe)""",
        ).param("id", id).param("t", template).param("p", position).param("l", "Pessoa $position")
            .param("th", "/pessoas/teste-$position.jpg").param("x", x).param("y", y).param("s", seconds).param("pe", promptEn).update()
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

    private fun photoOf(user: UUID): UUID = UUID.randomUUID().also { id ->
        jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, :k, :key, 'image/png', 10, :h)")
            .param("id", id).param("u", user).param("k", AssetKind.PHOTO.name).param("key", "users/$user/$id.bin").param("h", "0".repeat(64)).update()
    }

    private fun peopleOf(template: UUID) = templates.list(null, 100).first { it.id == template }.people
    private fun maxPeopleOf(template: UUID) = templates.list(null, 100).first { it.id == template }.maxPeople

    // ---------- desligado por defeito ----------

    @Test
    fun `by default nobody is offered and the api shows no people`() {
        val t = template(); person(t, 1); person(t, 2)
        assertTrue(peopleOf(t).isEmpty())
    }

    @Test
    fun `without an active price the provider alone does not switch the feature on`() {
        provider.personPick = true
        setPrice(false)
        val t = template(); person(t, 1)
        assertTrue(peopleOf(t).isEmpty(), "sem preco ativo nao ha escolha de pessoa (e o travao que o fundador controla)")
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
        assertEquals(2, maxPeopleOf(t), "o ecra sabe quantas fotos o motor aceita")
        provider.maxPeople = 1
        assertEquals(1, maxPeopleOf(t), "um motor que troca uma pessoa de cada vez: o ecra deixa escolher so uma")
        provider.maxPeople = 4
        assertEquals("/pessoas/teste-1.jpg", people.first().thumbUrl)
        // O ponto (x,y,segundo) e dado interno do fornecedor: a vista nem tem esses campos.
        // Comparar as CHAVES e nao procurar digitos: os ids sao UUIDs aleatorios e podem conter "222" por acaso (teste intermitente).
        val tree = com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().valueToTree<com.fasterxml.jackson.databind.JsonNode>(people)
        tree.forEach { assertEquals(setOf("id", "position", "label", "thumbUrl"), it.fieldNames().asSequence().toSet(), it.toString()) }
    }

    @Test
    fun `a trend whose original sound is not approved offers no people and refuses the person`() {
        provider.personPick = true; setPrice(true)
        val (u, p) = readyUser()
        val mute = template(sound = false); val who = person(mute, 1)
        assertTrue(peopleOf(mute).isEmpty(), "o resultado leva sempre o som do video original: sem som aprovado nao se oferece")
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, mute, null, null, who)) }
        assertEquals(200, ledger.balance(u).toInt())
        assertEquals(null, provider.lastRequest)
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
        val price = ownerJdbc.sql("SELECT coins FROM job_prices WHERE job_type = 'CHARACTER_REPLACE'").query { rs, _ -> rs.getInt(1) }.single()
        assertEquals(200 - price, ledger.balance(u).toInt(), "debita exatamente o preco da tabela")
        val req = assertNotNull(provider.lastRequest)
        assertEquals(JobType.CHARACTER_REPLACE, req.jobType)
        assertEquals(412, req.target?.x); assertEquals(655, req.target?.y); assertEquals(1.03, req.target?.seconds)
        assertEquals(8, req.durationSeconds)
        val stored = jdbc.sql("SELECT target_person_id FROM generation_jobs WHERE id = :id").param("id", job.id).query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        assertEquals(who, stored)
    }

    @Test
    fun `the english description reaches the provider but never the api`() {
        provider.personPick = true; setPrice(true)
        val (u, p) = readyUser()
        val t = template(); person(t, 1, promptEn = "the man in the dark suit on the left")
        val who = person(t, 2, promptEn = "the man in the t-shirt on the right")
        generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, null, null, who))
        assertEquals("the man in the t-shirt on the right", provider.lastRequest?.target?.description)
        val json = com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().writeValueAsString(peopleOf(t))
        assertTrue("t-shirt" !in json && "prompt" !in json && "description" !in json, json)
    }

    // ---------- uma foto por pessoa ----------

    @Test
    fun `each person of the duo gets its own photo, in video order, for the price of one video`() {
        provider.personPick = true; setPrice(true)
        val (u, photo1) = readyUser()
        val photo2 = photoOf(u)
        val t = template()
        val right = person(t, 2, promptEn = "the man in the t-shirt on the right")
        val left = person(t, 1, promptEn = "the man in the suit on the left")
        // O cliente da a foto 1 a pessoa da DIREITA e a foto 2 a da esquerda: a ordem enviada segue a posicao no video, nao a do pedido.
        val job = generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, photo1, null, t, null, null, right, listOf(PersonPhoto(left, photo2))))
        val price = ownerJdbc.sql("SELECT coins FROM job_prices WHERE job_type = 'CHARACTER_REPLACE'").query { rs, _ -> rs.getInt(1) }.single()
        assertEquals(200 - price, ledger.balance(u).toInt(), "um so debito, seja qual for o numero de fotos")
        val req = assertNotNull(provider.lastRequest)
        val people = req.people()
        assertEquals(2, people.size)
        assertEquals(listOf(1, 2), people.map { it.target.position }, "esquerda -> direita")
        assertEquals(listOf("the man in the suit on the left", "the man in the t-shirt on the right"), people.map { it.target.description })
        assertTrue(people[0].photoUrl.contains(photo2.toString()) && people[1].photoUrl.contains(photo1.toString()), people.toString())
        assertEquals(2, req.peopleInTrend)
        val rows = jdbc.sql("SELECT person_id, photo_asset_id FROM job_person_photos WHERE job_id = :j").param("j", job.id)
            .query { rs, _ -> rs.getObject(1, UUID::class.java) to rs.getObject(2, UUID::class.java) }.list().toMap()
        assertEquals(mapOf(right to photo1, left to photo2), rows)
        val primary = jdbc.sql("SELECT photo_asset_id, target_person_id FROM generation_jobs WHERE id = :id").param("id", job.id)
            .query { rs, _ -> rs.getObject(1, UUID::class.java) to rs.getObject(2, UUID::class.java) }.single()
        assertEquals(photo1 to right, primary, "as colunas antigas guardam o primeiro par do pedido")
    }

    @Test
    fun `only one of two people replaced keeps the other, and the provider is told`() {
        provider.personPick = true; setPrice(true)
        val (u, p) = readyUser()
        val t = template(); person(t, 1); val right = person(t, 2)
        generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, null, null, right))
        val req = assertNotNull(provider.lastRequest)
        assertEquals(1, req.people().size)
        assertEquals(2, req.peopleInTrend)
    }

    @Test
    fun `the same person twice, or more people than the provider takes, is refused and nothing is charged`() {
        provider.personPick = true; setPrice(true)
        val (u, p) = readyUser(); val p2 = photoOf(u)
        val t = template(); val a = person(t, 1); val b = person(t, 2)
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, null, null, a, listOf(PersonPhoto(a, p2)))) }
        provider.maxPeople = 1
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, null, null, a, listOf(PersonPhoto(b, p2)))) }
        assertEquals(200, ledger.balance(u).toInt())
        assertEquals(null, provider.lastRequest)
    }

    @Test
    fun `a second photo of another user, or a second person of another trend, is refused`() {
        provider.personPick = true; setPrice(true)
        val (u, p) = readyUser(); val (other, otherPhoto) = readyUser()
        val t = template(); val a = person(t, 1); val b = person(t, 2)
        val foreignTrend = template(); val c = person(foreignTrend, 1)
        assertThrows<com.motionme.exception.NotFoundException> { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, null, null, a, listOf(PersonPhoto(b, otherPhoto)))) }
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, null, null, a, listOf(PersonPhoto(c, photoOf(u))))) }
        assertEquals(200, ledger.balance(u).toInt())
        assertEquals(200, ledger.balance(other).toInt())
        assertEquals(null, provider.lastRequest)
    }

    @Test
    fun `more people are only allowed for a character replace`() {
        provider.personPick = true; setPrice(true)
        val (u, p) = readyUser()
        val t = template(); val a = person(t, 1)
        assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.MOTION_TRANSFER, p, null, t, null, null, null, listOf(PersonPhoto(a, photoOf(u))))) }
        assertEquals(200, ledger.balance(u).toInt())
    }

    @Test
    fun `the upload purge keeps the photos of a job still running, extra ones included`() {
        provider.personPick = true; setPrice(true)
        val (u, p1) = readyUser(); val p2 = photoOf(u)
        val t = template(); val a = person(t, 1); val b = person(t, 2)
        val job = generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p1, null, t, null, null, a, listOf(PersonPhoto(b, p2))))
        assertEquals(JobStatus.PROCESSING, job.status)
        ownerJdbc.sql("UPDATE assets SET created_at = now() - interval '400 days' WHERE id IN (:a, :b)").param("a", p1).param("b", p2).update()
        worker.purgeOldUploads()
        val purged = ownerJdbc.sql("SELECT id FROM assets WHERE id IN (:a, :b) AND purged_at IS NOT NULL").param("a", p1).param("b", p2).query { rs, _ -> rs.getObject(1, UUID::class.java) }.list()
        assertEquals(emptyList(), purged, "enquanto o job corre, nenhuma das duas fotos pode ser apagada")
    }

    @Test
    fun `the app role can write the photo pairs but never change or delete them`() {
        val (u, p) = readyUser(); val t = template(); val a = person(t, 1)
        provider.personPick = true; setPrice(true)
        val job = generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, null, null, a))
        assertEquals(1, jdbc.sql("SELECT count(*) FROM job_person_photos WHERE job_id = :j").param("j", job.id).query { rs, _ -> rs.getInt(1) }.single())
        assertThrows<Exception> { jdbc.sql("UPDATE job_person_photos SET person_id = person_id WHERE job_id = :j").param("j", job.id).update() }
        assertThrows<Exception> { jdbc.sql("DELETE FROM job_person_photos WHERE job_id = :j").param("j", job.id).update() }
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

    @Autowired lateinit var pricing: com.motionme.service.PricingService
    @Autowired lateinit var props: com.motionme.config.AppProperties

    @Test
    fun `the approved price clears the minimum margin on the measured cost`() {
        // Nao le `active`: os outros testes ligam e desligam a linha na base partilhada (ver a migracao V38 abaixo).
        fun row(line: String) = ownerJdbc.sql("SELECT coins, est_provider_cost_cents FROM job_prices WHERE job_type = :l").param("l", line)
            .query { rs, _ -> rs.getInt(1) to rs.getInt(2) }.single()
        assertEquals(100 to 215, row("CHARACTER_REPLACE"), "ate 8 s: 4,99 EUR = 1 video (V40), decisao do fundador")
        assertEquals(130 to 280, row("CHARACTER_REPLACE_LONG"), "mais de 8 s: fica como estava (V38)")
        val p = props.pricing
        val net = pricing.worstNetCentsPerCoin(p.vatRate, p.gatewayFeePct, p.gatewayFeeFixedCents)
        // Ritmo mais caro MEDIDO no H3 Max a 768P: 0,28 US$/s. Cambio BCE 23/12/2026: 1 EUR = 1,0678 US$. Os videos de "8 s" tem 8,04 s.
        val measuredCents = { seconds: Double -> kotlin.math.ceil(seconds * 0.28 / 1.0678 * 100).toInt() }
        assertTrue(row("CHARACTER_REPLACE").second >= measuredCents(8.04), "o custo guardado tem de cobrir o ritmo mais caro medido")
        assertTrue(row("CHARACTER_REPLACE_LONG").second >= measuredCents(props.pricing.maxVideoSeconds.toDouble()))
        for (line in listOf("CHARACTER_REPLACE", "CHARACTER_REPLACE_LONG")) {
            val (coins, cost) = row(line)
            assertTrue(coins * net >= cost * p.minMargin, "$line: este preco nao pode derrubar o PricingGuard no arranque")
        }
        assertTrue(row("CHARACTER_REPLACE").first * net < row("CHARACTER_REPLACE_LONG").second * p.minMargin, "e por isto que os longos tem preco proprio")
    }

    @Test
    fun `a short trend costs 100 coins and a long one 130, and the screen shows what is charged`() {
        provider.personPick = true; setPrice(true)
        for ((seconds, coins) in listOf(6 to 100, 8 to 100, 9 to 130, 10 to 130)) {
            val (u, p) = readyUser()
            val t = template(seconds = seconds); val who = person(t, 1)
            assertEquals(coins, templates.list(null, 100).single { it.id == t }.pickCoins, "$seconds s: preco mostrado")
            val job = generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, t, null, null, who))
            assertEquals(JobType.CHARACTER_REPLACE, job.type)
            assertEquals(200 - coins, ledger.balance(u).toInt(), "$seconds s: moedas cobradas")
        }
    }

    @Test
    fun `switching off the long price hides and refuses only the long trends`() {
        provider.personPick = true; setPrice(true)
        val short = template(seconds = 8); val long = template(seconds = 10)
        val a = person(short, 1); val b = person(long, 1)
        val (u, p) = readyUser()
        ownerJdbc.sql("UPDATE job_prices SET active = false WHERE job_type = 'CHARACTER_REPLACE_LONG'").update()
        try {
            val views = templates.list(null, 100).associateBy { it.id }
            assertEquals(1, views.getValue(short).people.size)
            assertTrue(views.getValue(long).people.isEmpty())
            assertEquals(null, views.getValue(long).pickCoins)
            val e = assertThrows<BadRequestException> { generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, long, null, null, b)) }
            assertEquals("PERSON_PICK_NOT_AVAILABLE", e.code)
            assertEquals(200, ledger.balance(u).toInt(), "nada debitado")
            generation.create(u, CreateJob(JobType.CHARACTER_REPLACE, p, null, short, null, null, a))
            assertEquals(100, ledger.balance(u).toInt())
        } finally {
            ownerJdbc.sql("UPDATE job_prices SET active = true WHERE job_type = 'CHARACTER_REPLACE_LONG'").update()
        }
    }

    @Test
    fun `V40 only changes the price the founder knew`() {
        val sql = javaClass.classLoader.getResource("db/migration/V40__video_ate_8s_a_100_moedas.sql")!!.readText()
        val stmt = sql.lines().filterNot { it.trimStart().startsWith("--") }.joinToString(" ")
        assertTrue("coins = 130 AND est_provider_cost_cents = 280" in stmt, stmt)
        assertTrue("coin_packages" !in stmt, "os pacotes e o Stripe nao mudam")
    }

    /** A decisao do fundador ("Ativar a 130") vive na V38: so liga o preco aprovado, nao outro qualquer. Le o SQL (a linha muda entre testes). */
    @Test
    fun `the activation migration only switches on the founder-approved price`() {
        val sql = javaClass.classLoader.getResource("db/migration/V38__ativar_escolha_de_pessoa_a_130.sql")!!.readText()
        val stmt = sql.lines().filterNot { it.trimStart().startsWith("--") }.joinToString(" ")
        assertTrue("SET active = true" in stmt && "job_type = 'CHARACTER_REPLACE'" in stmt, stmt)
        assertTrue("coins = 130" in stmt && "est_provider_cost_cents = 280" in stmt, "so o preco aprovado: $stmt")
        assertEquals(1, Regex("UPDATE").findAll(stmt).count(), "uma so alteracao, so desta linha")
    }

    /**
     * Le o SQL da migracao em vez da base: outros testes (CatalogPackageTest) apagam os trends semeados na base partilhada,
     * por isso um teste que dependesse das linhas semeadas passaria ou falharia conforme a ordem de execucao.
     */
    @Test
    fun `the migration describes only the two men of the duo`() {
        val sql = javaClass.classLoader.getResource("db/migration/V35__pessoa_h3max_custo_e_descricao.sql")!!.readText()
        val described = Regex("UPDATE template_people p SET prompt_en = '([^']+)'[\\s\\S]*?t\\.slug = '([^']+)' AND p\\.position = (\\d)")
            .findAll(sql).map { Triple(it.groupValues[2], it.groupValues[3].toInt(), it.groupValues[1]) }.toList()
        assertEquals(
            listOf(
                Triple("dupla-no-teclado", 1, "the man in the dark suit standing on the left"),
                Triple("dupla-no-teclado", 2, "the man in the t-shirt standing on the right"),
            ),
            described,
        )
    }
}
