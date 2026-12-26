package com.motionme.email

import org.junit.jupiter.api.Test
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmailTemplateTest {
    private val site = "https://baila.pt"
    private val template = EmailTemplate("Baila", site)
    private val pedido = UUID.fromString("5b0f6a52-3c0e-4f0a-9a55-0d8f6f1f2a10")

    private fun all(canReply: Boolean = false) = EmailMessages("Baila", site, canReply).let { m ->
        mapOf(
            "1-confirmar-email" to m.verification("tok_EN-123_abc"),
            "2-ja-tem-conta" to m.alreadyRegistered(),
            "3-codigo" to m.passwordResetCode("482913"),
            "4-palavra-passe-alterada" to m.passwordChanged(),
            "5-compra" to m.purchase(pedido, 100, 499, "eur", Instant.parse("2026-07-01T10:05:00Z")),
            "6-video-pronto" to m.videoReady(),
        )
    }

    @Test
    fun `the text and the html versions carry the same words and links`() {
        all().forEach { (name, c) ->
            val html = template.html(c)
            val text = template.text(c)
            val visible = html.substringAfter("<h1").substringAfter(">").replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ")
            c.blocks.forEach { b ->
                val (words, url) = when (b) {
                    is EmailBlock.Paragraph -> listOf(b.text) to null
                    is EmailBlock.Note -> listOf(b.text) to null
                    is EmailBlock.Code -> listOf(b.value) to null
                    is EmailBlock.Button -> listOf(b.label) to b.url
                    is EmailBlock.Link -> listOf(b.before.trim(), b.label) to b.url
                    is EmailBlock.Details -> b.rows.flatMap { listOf(it.first, it.second) } to null
                }
                words.forEach { w ->
                    assertTrue(text.contains(w), "$name: falta no texto: $w")
                    assertTrue(visible.contains(w.replace(">", "&gt;")), "$name: falta no html: $w")
                }
                if (url != null) {
                    assertTrue(text.contains(url), "$name: falta o link no texto: $url")
                    assertTrue(html.contains("href=\"$url\""), "$name: falta o link no html: $url")
                }
            }
        }
    }

    @Test
    fun `links go only to our site or to the complaints book`() {
        all().forEach { (name, c) ->
            Regex("href=\"([^\"]+)\"").findAll(template.html(c)).map { it.groupValues[1] }.forEach {
                assertTrue(it == site || it.startsWith("$site/") || it == "https://www.livroreclamacoes.pt", "$name: link estranho $it")
            }
        }
    }

    @Test
    fun `no images and small enough for gmail not to cut it`() {
        all().forEach { (name, c) ->
            val html = template.html(c)
            assertFalse(html.contains("<img") || html.contains("url("), "$name: tem imagem")
            assertTrue(html.toByteArray().size < 60_000, "$name: ${html.toByteArray().size} bytes (o Gmail corta aos 102 KB)")
            assertFalse(html.contains("*") && Regex("\\*\\w+\\*").containsMatchIn(html), "$name: asteriscos por converter")
            assertFalse(template.text(c).contains("*"), "$name: asteriscos no texto")
            assertFalse(html.contains("null") || template.text(c).contains("null"), "$name: valor por preencher")
        }
    }

    @Test
    fun `values are escaped so nothing can inject html`() {
        val evil = EmailTemplate("<script>x</script>", site).html(EmailMessages("<b>M</b>", site, false).verification("a\"><img src=x>"))
        assertFalse(evil.contains("<script>") || evil.contains("<b>M") || evil.contains("<img"))
    }

    @Test
    fun `a reply is only asked for when somebody receives it`() {
        val semCaixa = all(canReply = false).values.map { template.text(it).lowercase() }
        assertTrue(semCaixa.none { it.contains("responda a este email") })
        assertTrue(semCaixa.all { it.contains("não recebe respostas") })
        val comCaixa = all(canReply = true).values.map { template.text(it).lowercase() }
        assertEquals(2, comCaixa.count { it.contains("responda a este email") })
        assertTrue(comCaixa.none { it.contains("não recebe respostas") })
    }

    @Test
    fun `the purchase keeps the legal text, the price and the waiver in lisbon time`() {
        val t = template.text(all().getValue("5-compra"))
        listOf("4,99 €", "IVA incluído", pedido.toString(), "livre resolução de 14 dias", "01/07/2026 às 11:05, hora de Lisboa", "https://www.livroreclamacoes.pt")
            .forEach { assertTrue(t.contains(it), "falta: $it") }
        val semRenuncia = template.text(EmailMessages("Baila", site, false).purchase(pedido, 100, 1005, "usd", null))
        assertTrue(semRenuncia.contains("10,05 USD") && !semRenuncia.contains("aceite em"))
    }

    /** Deixa os emails em build/email-preview para se verem no browser. */
    @Test
    fun `writes previews`() {
        val brand = System.getenv("PREVIEW_BRAND") ?: "SelfieMotion"
        val url = "https://${brand.lowercase()}.com"
        val m = EmailMessages(brand, url, false)
        val t = EmailTemplate(brand, url)
        val dir = File("build/email-preview").apply { mkdirs() }
        mapOf(
            "1-confirmar-email" to m.verification("Zk3vQ8n2T5yLw0aXr7Pd4sJhUe9BcMf1"), "2-ja-tem-conta" to m.alreadyRegistered(),
            "3-codigo" to m.passwordResetCode("482913"), "4-palavra-passe-alterada" to m.passwordChanged(),
            "5-compra" to m.purchase(pedido, 100, 499, "eur", Instant.parse("2026-12-26T00:48:00Z")), "6-video-pronto" to m.videoReady(),
        ).forEach { (n, c) -> File(dir, "$n.html").writeText(t.html(c)); File(dir, "$n.txt").writeText(t.text(c)) }
        assertEquals(6, dir.listFiles { f -> f.extension == "html" }!!.size)
    }
}
