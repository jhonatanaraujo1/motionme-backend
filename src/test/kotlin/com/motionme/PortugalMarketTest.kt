package com.motionme

import com.motionme.exception.BadRequestException
import com.motionme.service.ConsentService
import com.motionme.service.PaymentService
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** ADR-018: mercado Portugal (EUR, IVA incluido, direito de desistencia, RGPD). */
class PortugalMarketTest : IntegrationTestBase() {
    @Autowired lateinit var payments: PaymentService
    @Autowired lateinit var consent: ConsentService

    @Test
    fun `catalog is in euro and the guard-approved prices are in place`() {
        val pk = payments.packages().associateBy { it.code }
        assertTrue(pk.values.all { it.currency.trim().equals("eur", ignoreCase = true) })
        assertEquals(499, pk.getValue("STARTER").priceCents)
        assertEquals(2199, pk.getValue("PRO").priceCents)
        assertEquals(5499, pk.getValue("MAX").priceCents)
        assertEquals(1300, pk.getValue("MAX").coins)
    }

    @Test
    fun `checkout without the withdrawal waiver is refused and leaves no payment row`() {
        val u = newUser()
        assertThrows<BadRequestException> { payments.createCheckout(u, "STARTER", false) }
        val n = jdbc.sql("SELECT count(*) FROM payments WHERE user_id = :u").param("u", u).query { rs, _ -> rs.getInt(1) }.single()
        assertEquals(0, n)
    }

    @Test
    fun `consent is v2 in european portuguese and mentions GDPR-relevant points`() {
        assertEquals("v2", consent.currentVersion)
        assertTrue(consent.currentText.contains("Espaço Económico Europeu"))
        assertTrue(consent.currentText.contains("90 dias"))
        assertTrue(consent.currentText.contains("retirar"))
    }

    @Test
    fun `database refuses templates longer than the cost cap`() {
        val ex = runCatching {
            ownerJdbc.sql(
                """INSERT INTO templates (id, slug, title, category, preview_url, reference_storage_key, duration_seconds, rights_basis)
                   VALUES (:id, :s, 'T', 'danca', 'https://cdn.example.test/p.mp4', 'templates/k.mp4', 11, 'Producao propria, contrato 001')""",
            ).param("id", UUID.randomUUID()).param("s", "long-" + UUID.randomUUID().toString().take(6)).update()
        }.exceptionOrNull()
        assertTrue(ex != null, "an 11 s template must be rejected")
    }

    @Test
    fun `a confirmed payment sends one durable-medium confirmation with the waiver, a repeat sends none`() {
        val u = newUser()
        val pkg = jdbc.sql("SELECT id FROM coin_packages WHERE code = 'STARTER'").query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        val pay = UUID.randomUUID()
        jdbc.sql("INSERT INTO payments (id, user_id, package_id, coins, amount_cents, currency, withdrawal_waiver_at) VALUES (:id, :u, :p, 100, 499, 'eur', now())")
            .param("id", pay).param("u", u).param("p", pkg).update()
        assertEquals(com.motionme.service.FulfillResult.CREDITED, payments.fulfill(pay, "cs_x_$pay", 499, "eur", "paid"))
        val mail = mailbox.awaitMail("$u@test.local")
        assertTrue(mail != null, "confirmation email expected")
        assertTrue(mail.text.contains("4,99 EUR"))
        assertTrue(mail.text.contains("livre resolução"))
        assertTrue(mail.text.contains(pay.toString()))
        assertEquals(com.motionme.service.FulfillResult.ALREADY_PAID, payments.fulfill(pay, "cs_x_$pay", 499, "eur", "paid"))
        Thread.sleep(200)
        assertEquals(1, mailbox.mailsTo("$u@test.local").size)
    }
}
