package com.motionme

import com.motionme.security.BffSecretPolicy
import com.motionme.service.AuthService
import com.motionme.service.RegistrationProfile
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.mock.env.MockEnvironment
import java.util.UUID
import kotlin.test.assertEquals

/** SEC-11 (teto de emails por destinatario no registo) e arranque seguro do segredo do BFF em producao. */
class SecurityHardeningTest : IntegrationTestBase() {
    @Autowired lateinit var auth: AuthService

    private val profile = RegistrationProfile("Teste Auditoria", null, null, false)
    private val pw = "a-long-enough-pass"

    @Test
    fun `repeated registration of an unverified e-mail cannot flood the victim's inbox`() {
        val e = "flood-${UUID.randomUUID()}@test.local"
        repeat(9) { auth.register(e, pw, profile) }
        Thread.sleep(1000)
        // 1 e-mail do registo inicial + no maximo 5 por hora nas repeticoes
        assertEquals(6, mailbox.mailsTo(e).size)
    }

    @Test
    fun `repeated registration of an already verified e-mail is capped too`() {
        val e = "flood-${UUID.randomUUID()}@test.local"
        auth.register(e, pw, profile)
        jdbc.sql("UPDATE users SET email_verified_at = now() WHERE lower(email) = :e").param("e", e.lowercase()).update()
        Thread.sleep(500)
        val before = mailbox.mailsTo(e).size
        repeat(9) { auth.register(e, pw, profile) }
        Thread.sleep(1000)
        assertEquals(5, mailbox.mailsTo(e).size - before)
    }

    @Test
    fun `prod refuses to boot without a strong BFF shared secret`() {
        val prod = MockEnvironment().also { it.setActiveProfiles("prod") }
        assertThrows<IllegalStateException> { BffSecretPolicy.verify(prod, "") }
        assertThrows<IllegalStateException> { BffSecretPolicy.verify(prod, "too-short") }
        BffSecretPolicy.verify(prod, "x".repeat(32))
        // dev/test nao exigem o segredo
        BffSecretPolicy.verify(MockEnvironment().also { it.setActiveProfiles("local") }, "")
    }
}
