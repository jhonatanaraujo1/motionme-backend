package com.motionme

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@AutoConfigureMockMvc
class EmailVerificationTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: MockMvc

    private val pw = "a-long-enough-pass"
    private fun email() = "ev-${UUID.randomUUID()}@test.local"
    private fun register(e: String) = mvc.postJson("/api/v1/auth/register", """{"email":"$e","password":"$pw",$REGISTER_REQUIRED}""")
    private fun login(e: String, p: String = pw) = mvc.postJson("/api/v1/auth/login", """{"email":"$e","password":"$p"}""")
    private fun verify(t: String) = mvc.postJson("/api/v1/auth/verify-email", """{"token":"$t"}""")

    @Test
    fun `register sends a verification mail and returns no jwt`() {
        val e = email()
        val body = register(e).andExpect(status().isAccepted).andReturn().response.contentAsString
        assertFalse(body.contains("token"), "register must not hand out a session")
        val mail = assertNotNull(mailbox.awaitMail(e))
        assertTrue(mail.text.contains("http://localhost:3000/verify-email?token="))
        assertTrue(assertNotNull(mail.html).contains("href=\"http://localhost:3000/verify-email?token=${mailbox.tokenOf(mail)}\""))
    }

    @Test
    fun `unverified account cannot log in but wrong password stays a plain 401`() {
        val e = email()
        register(e).andExpect(status().isAccepted)
        login(e).andExpect(status().isForbidden).andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"))
        login(e, "totally-wrong-password").andExpect(status().isUnauthorized)
        login(email()).andExpect(status().isUnauthorized) // e-mail inexistente: igual a senha errada
    }

    @Test
    fun `register response is identical whether the e-mail exists or not`() {
        val e = email()
        mvc.registerVerifyLogin(mailbox, e) // conta verificada existente
        val fresh = register(email()).andExpect(status().isAccepted).andReturn().response
        val existing = register(e).andExpect(status().isAccepted).andReturn().response
        assertEquals(fresh.contentAsString, existing.contentAsString)
        assertEquals(fresh.status, existing.status)
        // dono do e-mail recebe aviso (e nao um novo link de verificacao)
        val notice = assertNotNull(mailbox.awaitMail(e, alreadySeen = 1))
        assertFalse(notice.text.contains("verify-email?token="))
    }

    @Test
    fun `token verifies once, then login works and reuse fails`() {
        val e = email()
        register(e).andExpect(status().isAccepted)
        val token = mailbox.tokenOf(assertNotNull(mailbox.awaitMail(e)))
        verify(token).andExpect(status().isNoContent)
        login(e).andExpect(status().isOk)
        verify(token).andExpect(status().isBadRequest)
    }

    @Test
    fun `invalid and expired tokens are rejected with the same generic error`() {
        verify("not-a-real-token").andExpect(status().isBadRequest)
        val e = email()
        register(e).andExpect(status().isAccepted)
        val token = mailbox.tokenOf(assertNotNull(mailbox.awaitMail(e)))
        jdbc.sql("UPDATE email_verification_tokens SET expires_at = now() - interval '1 minute' WHERE user_id = (SELECT id FROM users WHERE lower(email) = :e)")
            .param("e", e.lowercase()).update()
        verify(token).andExpect(status().isBadRequest)
        login(e).andExpect(status().isForbidden)
    }

    @Test
    fun `token is stored only as a hash`() {
        val e = email()
        register(e).andExpect(status().isAccepted)
        val token = mailbox.tokenOf(assertNotNull(mailbox.awaitMail(e)))
        val raw = jdbc.sql("SELECT count(*) FROM email_verification_tokens WHERE token_hash = :t").param("t", token)
            .query { rs, _ -> rs.getLong(1) }.single()
        assertEquals(0, raw)
    }

    @Test
    fun `resend is uniform, only mails unverified accounts, and has a cooldown`() {
        val e = email()
        register(e).andExpect(status().isAccepted)
        assertNotNull(mailbox.awaitMail(e))
        val ghost = email()
        val r1 = mvc.postJson("/api/v1/auth/resend-verification", """{"email":"$ghost"}""").andExpect(status().isAccepted).andReturn().response
        val r2 = mvc.postJson("/api/v1/auth/resend-verification", """{"email":"$e"}""").andExpect(status().isAccepted).andReturn().response
        assertEquals(r1.contentAsString, r2.contentAsString)
        Thread.sleep(300)
        assertNull(mailbox.mailsTo(ghost).firstOrNull(), "unknown address must not receive mail")
        assertEquals(1, mailbox.mailsTo(e).size, "60s cooldown: no second token right after the first")
        // fora do cooldown, reenvia
        jdbc.sql("UPDATE email_verification_tokens SET created_at = now() - interval '5 minutes' WHERE user_id = (SELECT id FROM users WHERE lower(email) = :e)")
            .param("e", e.lowercase()).update()
        mvc.postJson("/api/v1/auth/resend-verification", """{"email":"$e"}""").andExpect(status().isAccepted)
        assertNotNull(mailbox.awaitMail(e, alreadySeen = 1))
    }
}
