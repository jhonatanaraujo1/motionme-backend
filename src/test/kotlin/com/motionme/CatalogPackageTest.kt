package com.motionme

import com.motionme.exception.NotFoundException
import com.motionme.service.TemplateService
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Corre os 3 SQL REAIS do pacote do catalogo (scripts/catalogo-2026-12) contra o schema migrado, como a role dona.
 * Prova que: o passo 1 insere os 6 templates INATIVOS (nada aparece nem se pode usar), e idempotente, respeita as
 * restricoes do produto; o passo 2 liga o som so por SQL; o passo 3 publica. Se o schema mudar e o SQL partir, falha aqui
 * e nao em producao.
 */
class CatalogPackageTest : IntegrationTestBase() {
    @Autowired lateinit var templates: TemplateService

    private val dir = Path.of("scripts", "catalogo-2026-12")
    private val slugs = listOf("danca-da-consoada", "onda-de-ombros", "vira-e-olha", "neon-sem-cortes", "reencontro", "postal-da-falesia")
    private val swapSlugs = setOf("vira-e-olha", "neon-sem-cortes", "reencontro", "postal-da-falesia")

    private val migration = Path.of("src", "main", "resources", "db", "migration", "V26__catalogo_inicial_piloto.sql")

    // Os 7 videos do fundador (V27, ADR-043): ativos, mudos, sem troca de pessoa, a seguir aos 6 do piloto.
    private val founderSlugs = listOf(
        "dupla-no-teclado", "cantor-e-o-rato", "pontape-de-bicicleta", "detido-com-estilo",
        "cachorros-no-teclado", "chegada-ao-evento", "dueto-no-microfone",
    )
    private val founderMigration = Path.of("src", "main", "resources", "db", "migration", "V27__catalogo_fundador_7_videos.sql")

    private fun run(file: String) = run(dir.resolve(file))

    private fun run(path: Path) {
        assertTrue(Files.exists(path), "falta $path (o teste corre na raiz do projeto)")
        val sql = Files.readAllLines(path, Charsets.UTF_8).filterNot { it.trimStart().startsWith("--") }.joinToString("\n")
        sql.split(";").map { it.trim() }.filter { it.isNotEmpty() }.forEach { ownerJdbc.sql(it).update() }
    }

    private fun clean() {
        ownerJdbc.sql("DELETE FROM templates WHERE slug IN (:s)").param("s", slugs + founderSlugs).update()
    }

    @BeforeEach fun before() = clean()
    @AfterEach fun after() = clean()

    private fun rows(which: List<String> = slugs) = ownerJdbc.sql(
        "SELECT slug, category, badge, preview_url, reference_storage_key, duration_seconds, rights_basis, supports_swap, active, keeps_original_sound, sort_order " +
            "FROM templates WHERE slug IN (:s) ORDER BY sort_order",
    ).param("s", which).query { rs, _ ->
        mapOf(
            "slug" to rs.getString(1), "category" to rs.getString(2), "badge" to rs.getString(3), "preview" to rs.getString(4),
            "key" to rs.getString(5), "dur" to rs.getInt(6), "rights" to rs.getString(7), "swap" to rs.getBoolean(8),
            "active" to rs.getBoolean(9), "sound" to rs.getBoolean(10), "order" to rs.getInt(11),
        )
    }.list()

    @Test
    fun `step 1 inserts the six templates inactive, invisible and unusable`() {
        run("1-inserir-templates.sql")
        val r = rows()
        assertEquals(slugs, r.map { it["slug"] })
        assertTrue(r.none { it["active"] == true }, "nenhum pode nascer ativo")
        assertTrue(r.none { it["sound"] == true }, "o som e uma decisao separada (passo 2)")
        val visible = templates.list(null, 100).map { it.slug }
        assertTrue(slugs.none { it in visible }, "inativos nao aparecem na API publica")
        val id = ownerJdbc.sql("SELECT id FROM templates WHERE slug = 'onda-de-ombros'").query(java.util.UUID::class.java).single()
        assertFailsWith<NotFoundException> { templates.requireActive(id) }
    }

    @Test
    fun `step 1 is idempotent`() {
        run("1-inserir-templates.sql")
        run("1-inserir-templates.sql")
        assertEquals(6, rows().size)
    }

    @Test
    fun `every row follows the product rules`() {
        run("1-inserir-templates.sql")
        for (t in rows()) {
            val slug = t["slug"] as String
            assertTrue((t["dur"] as Int) in 1..10, "$slug: duracao fora de 1..10 s")
            assertEquals("https://motionme-ai.vercel.app/previews/$slug.mp4", t["preview"])
            assertEquals("template/$slug/reference.mp4", t["key"])
            assertEquals("NOVO", t["badge"], "$slug: so ha dados para o selo NOVO")
            assertTrue((t["rights"] as String).contains("Geracao propria") && (t["rights"] as String).contains("job "), "$slug: base de direitos sem origem")
            assertEquals(slug in swapSlugs, t["swap"], "$slug: supports_swap")
        }
        assertEquals("danca-da-consoada", rows().first()["slug"], "a trend de Natal vai primeiro")
        assertEquals(setOf("danca", "trend", "cinema", "cenas"), rows().map { it["category"] }.toSet())
    }

    @Test
    fun `step 3 publishes them in order and keeps sound off`() {
        run("1-inserir-templates.sql")
        run("3-ativar-templates.sql")
        val visible = templates.list(null, 100).map { it.slug }.filter { it in slugs }
        assertEquals(slugs, visible)
        assertTrue(rows().none { it["sound"] == true }, "publicar nao liga o som")
    }

    @Test
    fun `step 2 turns the sound on only for the templates in the file and requireActive reflects it`() {
        run("1-inserir-templates.sql")
        run("2-ligar-som.sql")
        run("3-ativar-templates.sql")
        assertTrue(rows().all { it["sound"] == true })
        val id = ownerJdbc.sql("SELECT id FROM templates WHERE slug = 'reencontro'").query(java.util.UUID::class.java).single()
        assertTrue(templates.requireActive(id).keepsOriginalSound)
    }

    @Test
    fun `migration V26 publishes the six with sound on, in order, with the exact storage keys`() {
        // O Flyway ja a correu no arranque; limpamos e voltamos a correr o proprio ficheiro para o provar de forma estavel.
        run(migration)
        val r = rows()
        assertEquals(slugs, r.map { it["slug"] }, "ordem de apresentacao (Consoada primeiro)")
        assertTrue(r.all { it["active"] == true && it["sound"] == true }, "ativos e com som (decisao do fundador, 18/12)")
        r.forEach {
            val slug = it["slug"] as String
            assertEquals("template/$slug/reference.mp4", it["key"], "$slug: chave tem de ser igual a do ficheiro no bucket")
            assertEquals("https://motionme-ai.vercel.app/previews/$slug.mp4", it["preview"])
            assertEquals("NOVO", it["badge"])
            assertEquals(slug in swapSlugs, it["swap"], "$slug: supports_swap")
            assertTrue((it["dur"] as Int) in 1..10)
        }
        assertEquals(slugs, templates.list(null, 100).map { it.slug }.filter { it in slugs }, "aparecem na API publica, pela ordem")
        run(migration) // idempotente
        assertEquals(6, rows().size)
    }

    @Test
    fun `migration V27 publishes the seven founder videos muted, without swap, after the six`() {
        run(migration)
        run(founderMigration)
        val r = rows(founderSlugs)
        assertEquals(founderSlugs, r.map { it["slug"] }, "ordem de apresentacao")
        assertEquals((7..13).toList(), r.map { it["order"] }, "a seguir aos 6 do piloto (1..6)")
        assertTrue(r.all { it["active"] == true }, "ativos (decisao do fundador, 18/12)")
        assertTrue(r.none { it["sound"] == true }, "som nunca ouvido e sem licenca conhecida: mudos")
        assertTrue(r.none { it["swap"] == true }, "troca de pessoa nunca testada com estes clips")
        r.forEach {
            val slug = it["slug"] as String
            assertEquals("template/$slug/reference.mp4", it["key"], "$slug: chave tem de ser igual a do ficheiro no bucket")
            assertEquals("https://motionme-ai.vercel.app/previews/$slug.mp4", it["preview"])
            assertEquals("NOVO", it["badge"])
            assertTrue((it["dur"] as Int) in 1..10, "$slug: a base recusa mais de 10 s")
            assertTrue((it["category"] as String) in setOf("danca", "trend", "cinema", "cenas"), "$slug: categoria desconhecida no front")
            assertTrue((it["rights"] as String).contains("NAO verificados"), "$slug: a base de direitos tem de dizer a verdade")
        }
        assertEquals(slugs + founderSlugs, templates.list(null, 100).map { it.slug }.filter { it in slugs + founderSlugs },
            "os 13 aparecem na API publica, os 6 do piloto primeiro")
        run(founderMigration) // idempotente
        assertEquals(7, rows(founderSlugs).size)
    }

    @Test
    fun `V28 takes the puppies template off the public list because the provider always rejects it`() {
        run(migration)
        run(founderMigration)
        run(Path.of("src", "main", "resources", "db", "migration", "V28__retirar_cachorros_no_teclado.sql"))
        val r = rows(founderSlugs).associateBy { it["slug"] }
        assertEquals(false, r.getValue("cachorros-no-teclado")["active"], "o fal devolve 422 (sem corpo humano): nao se vende")
        assertTrue(founderSlugs.filter { it != "cachorros-no-teclado" }.all { r.getValue(it)["active"] == true }, "os outros 6 ficam no ar")
        val publicSlugs = templates.list(null, 100).map { it.slug }
        assertTrue("cachorros-no-teclado" !in publicSlugs, "a API publica nao o mostra")
        assertEquals(12, publicSlugs.count { it in slugs + founderSlugs }, "6 do piloto + 6 do fundador")
    }

    @Test
    fun `V30 takes the duet template off the public list because the provider always rejects it`() {
        run(migration)
        run(founderMigration)
        run(Path.of("src", "main", "resources", "db", "migration", "V30__retirar_dueto_no_microfone.sql"))
        val r = rows(founderSlugs).associateBy { it["slug"] }
        assertEquals(false, r.getValue("dueto-no-microfone")["active"], "o fal devolve 422 (sem tronco completo): nao se vende")
        assertTrue(founderSlugs.filter { it != "dueto-no-microfone" }.all { r.getValue(it)["active"] == true }, "os outros ficam como estavam")
        assertTrue("dueto-no-microfone" !in templates.list(null, 100).map { it.slug }, "a API publica nao o mostra")
    }

    @Test
    fun `V31 turns on person swap only for the single-person singer clip and the sound for the five live founder videos`() {
        run(migration)
        run(founderMigration)
        run(Path.of("src", "main", "resources", "db", "migration", "V28__retirar_cachorros_no_teclado.sql"))
        run(Path.of("src", "main", "resources", "db", "migration", "V30__retirar_dueto_no_microfone.sql"))
        val v31 = Path.of("src", "main", "resources", "db", "migration", "V31__troca_de_pessoa_e_som_do_fundador.sql")
        run(v31)
        val live = setOf("dupla-no-teclado", "cantor-e-o-rato", "pontape-de-bicicleta", "detido-com-estilo", "chegada-ao-evento")
        val f = rows(founderSlugs).associateBy { it["slug"] }
        assertEquals(setOf("cantor-e-o-rato"), f.filter { it.value["swap"] == true }.keys, "troca de pessoa so onde foi provada (uma so pessoa)")
        assertTrue(live.all { f.getValue(it)["sound"] == true }, "som ligado nos 5 que estao no ar")
        assertTrue(listOf("cachorros-no-teclado", "dueto-no-microfone").none { f.getValue(it)["sound"] == true }, "os retirados nao mudam")
        assertTrue(live.all { f.getValue(it)["active"] == true }, "continuam no ar")
        assertEquals(swapSlugs, rows().filter { it["swap"] == true }.map { it["slug"] }.toSet(), "o piloto nao muda")
        val api = templates.list(null, 100).associateBy { it.slug }
        assertEquals(true, api.getValue("cantor-e-o-rato").supportsSwap, "a API publica oferece a troca de pessoa")
        assertEquals(false, api.getValue("dupla-no-teclado").supportsSwap)
        run(v31) // idempotente
        assertEquals(setOf("cantor-e-o-rato"), rows(founderSlugs).filter { it["swap"] == true }.map { it["slug"] }.toSet())
    }

    @Test
    fun `V32 adds person swap to the bicycle kick only and leaves the trends where the swap picked the wrong person`() {
        run(migration)
        run(founderMigration)
        run(Path.of("src", "main", "resources", "db", "migration", "V28__retirar_cachorros_no_teclado.sql"))
        run(Path.of("src", "main", "resources", "db", "migration", "V30__retirar_dueto_no_microfone.sql"))
        run(Path.of("src", "main", "resources", "db", "migration", "V31__troca_de_pessoa_e_som_do_fundador.sql"))
        val v32 = Path.of("src", "main", "resources", "db", "migration", "V32__troca_de_pessoa_no_pontape_de_bicicleta.sql")
        run(v32)
        val f = rows(founderSlugs).associateBy { it["slug"] }
        assertEquals(setOf("cantor-e-o-rato", "pontape-de-bicicleta"), f.filter { it.value["swap"] == true }.keys, "troca so onde foi provada")
        listOf("dupla-no-teclado", "detido-com-estilo", "chegada-ao-evento").forEach {
            assertEquals(false, f.getValue(it)["swap"], "$it fica sem troca de pessoa (teste 19/12 falhou ou ficou ambiguo)")
        }
        assertEquals(true, f.getValue("pontape-de-bicicleta")["sound"], "o som da V31 nao muda")
        assertEquals(swapSlugs, rows().filter { it["swap"] == true && it["slug"] !in setOf("cantor-e-o-rato", "pontape-de-bicicleta") }.map { it["slug"] }.toSet(), "o piloto nao muda")
        assertEquals(true, templates.list(null, 100).first { it.slug == "pontape-de-bicicleta" }.supportsSwap)
        run(v32) // idempotente
        assertEquals(setOf("cantor-e-o-rato", "pontape-de-bicicleta"), rows(founderSlugs).filter { it["swap"] == true }.map { it["slug"] }.toSet())
    }

    @Test
    fun `V29 marks only the two horizontal videos as landscape previews and the public API exposes it`() {
        run(migration)
        run(founderMigration)
        // O ALTER TABLE ja correu no arranque (Flyway); com linhas novas so se reaplica o UPDATE da migracao.
        val file = Path.of("src", "main", "resources", "db", "migration", "V29__preview_deitada.sql")
        val updates = Files.readAllLines(file, Charsets.UTF_8).filterNot { it.trimStart().startsWith("--") }
            .joinToString("\n").split(";").map { it.trim() }.filter { it.startsWith("UPDATE") }
        assertEquals(1, updates.size)
        updates.forEach { ownerJdbc.sql(it).update() }
        val api = templates.list(null, 100).associateBy { it.slug }
        val landscape = (slugs + founderSlugs).filter { api[it]?.landscapePreview == true }.toSet()
        assertEquals(setOf("dupla-no-teclado", "dueto-no-microfone"), landscape, "so os dois horizontais ficam deitados")
        assertTrue(slugs.none { api.getValue(it).landscapePreview }, "os 6 do piloto sao verticais")
    }

    @Test
    fun `V27 slugs match the ones the media script prepares, so a file never goes to a key without a row`() {
        val script = Files.readString(dir.resolve("preparar_media_fundador.py"), Charsets.UTF_8)
        val fromScript = Regex("""\(".*?\.mp4", "([a-z0-9-]+)"\)""").findAll(script).map { it.groupValues[1] }.toList()
        assertEquals(founderSlugs, fromScript)
    }

    @Test
    fun `the runtime role cannot run the package scripts`() {
        // Defesa em camadas: a role da app so le templates. O pacote tem de ser corrido pela role DONA.
        run("1-inserir-templates.sql")
        val ex = runCatching { jdbc.sql("UPDATE templates SET active = true WHERE slug = 'onda-de-ombros'").update() }
        assertTrue(ex.isFailure, "a role da app nao pode publicar templates")
    }
}
