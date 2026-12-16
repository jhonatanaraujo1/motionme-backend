package com.motionme

import com.motionme.security.DevAuthPolicy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.mock.env.MockEnvironment
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID

/** Dev sem envio de email: com a flag ligada a conta nasce verificada. Em producao a flag e recusada no arranque. */
@AutoConfigureMockMvc
@SpringBootTest(properties = ["app.dev.auto-verify-email=true"])
class DevAutoVerifyTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: MockMvc

    private val pw = "a-long-enough-pass"
    private fun register(e: String, p: String = pw) = mvc.postJson("/api/v1/auth/register", """{"email":"$e","password":"$p",$REGISTER_REQUIRED}""")
    private fun login(e: String, p: String = pw) = mvc.postJson("/api/v1/auth/login", """{"email":"$e","password":"$p"}""")

    @Test
    fun `account is usable right after register without any email`() {
        val e = "dev-${UUID.randomUUID()}@test.local"
        register(e).andExpect(status().isAccepted).andExpect(jsonPath("$.autoVerified").value(true))
        login(e).andExpect(status().isOk)
        kotlin.test.assertTrue(mailbox.awaitMail(e, timeoutMs = 500) == null, "no verification mail should be sent")
    }

    @Test
    fun `an earlier unverified attempt can register again and log in with the new password`() {
        val e = "dev-${UUID.randomUUID()}@test.local"
        // conta antiga ficou por verificar (como se criada antes de ligar a flag)
        register(e).andExpect(status().isAccepted)
        jdbc.sql("UPDATE users SET email_verified_at = NULL WHERE lower(email) = lower(:e)").param("e", e).update()
        // login com a senha certa verifica contas antigas em dev; com senha errada continua 401
        login(e, "wrong-password-here-1").andExpect(status().isUnauthorized)
        login(e).andExpect(status().isOk)
        jdbc.sql("UPDATE users SET email_verified_at = NULL WHERE lower(email) = lower(:e)").param("e", e).update()
        register(e, "another-long-pass-1").andExpect(status().isAccepted).andExpect(jsonPath("$.autoVerified").value(true))
        login(e, "another-long-pass-1").andExpect(status().isOk)
    }

    @Test
    fun `the flag is refused outside local and test profiles`() {
        val prod = MockEnvironment().withProperty("app.dev.auto-verify-email", "true").also { it.setActiveProfiles("prod") }
        assertThrows<IllegalStateException> { DevAuthPolicy(prod) }
        val none = MockEnvironment().withProperty("app.dev.auto-verify-email", "true")
        assertThrows<IllegalStateException> { DevAuthPolicy(none) }
        val local = MockEnvironment().withProperty("app.dev.auto-verify-email", "true").also { it.setActiveProfiles("local") }
        kotlin.test.assertTrue(DevAuthPolicy(local).autoVerifyEmail)
        kotlin.test.assertFalse(DevAuthPolicy(MockEnvironment().also { it.setActiveProfiles("prod") }).autoVerifyEmail)
    }
}
