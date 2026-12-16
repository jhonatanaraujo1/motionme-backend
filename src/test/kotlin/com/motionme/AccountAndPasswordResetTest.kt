package com.motionme

import com.motionme.service.PtValidators
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@AutoConfigureMockMvc
class AccountAndPasswordResetTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: MockMvc

    private val pw = "a-long-enough-pass"
    private fun email() = "acc-${UUID.randomUUID()}@test.local"
    private fun json(s: String) = s

    private fun register(e: String, extra: String = "", required: String = REGISTER_REQUIRED) =
        mvc.postJson("/api/v1/auth/register", """{"email":"$e","password":"$pw",$required$extra}""")

    private data class Login(val jwt: String, val refresh: String)

    private fun verifiedLogin(e: String, extra: String = ""): Login {
        register(e, extra).andExpect(status().isAccepted)
        val mail = mailbox.awaitMail(e) ?: error("no verification mail")
        mvc.postJson("/api/v1/auth/verify-email", """{"token":"${mailbox.tokenOf(mail)}"}""").andExpect(status().isNoContent)
        return login(e, pw)
    }

    private fun login(e: String, p: String): Login {
        val body = mvc.postJson("/api/v1/auth/login", """{"email":"$e","password":"$p"}""")
            .andExpect(status().isOk).andReturn().response.contentAsString
        return Login(body.substringAfter("\"token\":\"").substringBefore("\""), body.substringAfter("\"refreshToken\":\"").substringBefore("\""))
    }

    private fun codeFrom(e: String, seen: Int = 0): String {
        val mail = mailbox.awaitMail(e, alreadySeen = seen) ?: error("no mail to $e")
        return Regex("(?m)^[0-9]{6}$").find(mail.text)?.value ?: error("no 6-digit code in: ${mail.text}")
    }

    @Test
    fun `registration stores a normalized profile and exposes it on me`() {
        val e = email()
        val l = verifiedLogin(e, ""","phone":"912 345 678","nif":"123 456 789","marketingOptIn":false""")
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer ${l.jwt}"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.fullName").value("Ana Silva"))
            .andExpect(jsonPath("$.phone").value("+351912345678"))
            .andExpect(jsonPath("$.nif").value("123456789"))
            .andExpect(jsonPath("$.marketingOptIn").value(false))
            .andExpect(jsonPath("$.emailVerified").value(true))
    }

    @Test
    fun `registration requires terms and adult declaration and rejects invalid phone and NIF`() {
        register(email(), required = """"fullName":"Ana Silva","acceptTerms":false,"adultDeclared":true""").andExpect(status().isBadRequest)
        register(email(), required = """"fullName":"Ana Silva","acceptTerms":true,"adultDeclared":false""").andExpect(status().isBadRequest)
        register(email(), required = """"fullName":"Ana","acceptTerms":true,"adultDeclared":true""").andExpect(status().isBadRequest)
        register(email(), ""","phone":"812345678"""").andExpect(status().isBadRequest)
        register(email(), ""","nif":"123456788"""").andExpect(status().isBadRequest)
    }

    @Test
    fun `NIF and phone validators`() {
        assertTrue(PtValidators.validNif("123456789"))
        assertFalse(PtValidators.validNif("123456788"))
        assertFalse(PtValidators.validNif("423456789"))
        assertEquals("+351961234567", PtValidators.phone("+351 961 234 567"))
        assertEquals("+351931234567", PtValidators.phone("00351931234567"))
        assertNull(PtValidators.phone("  "))
    }

    @Test
    fun `forgot password is uniform and a code resets the password once`() {
        val e = email()
        val l = verifiedLogin(e)
        val before = mailbox.mailsTo(e).size

        // Conta inexistente: mesma resposta, nenhum email.
        val ghost = email()
        mvc.postJson("/api/v1/auth/forgot-password", """{"email":"$ghost"}""").andExpect(status().isAccepted)
        assertTrue(mailbox.awaitMail(ghost, timeoutMs = 300) == null)

        mvc.postJson("/api/v1/auth/forgot-password", """{"email":"$e"}""").andExpect(status().isAccepted)
        val code = codeFrom(e, seen = before)
        val newPw = "another-long-pass-9"

        mvc.postJson("/api/v1/auth/reset-password", """{"email":"$e","code":"$code","newPassword":"$newPw"}""").andExpect(status().isNoContent)
        mvc.postJson("/api/v1/auth/login", """{"email":"$e","password":"$pw"}""").andExpect(status().isUnauthorized)
        login(e, newPw)
        // Codigo de uso unico.
        mvc.postJson("/api/v1/auth/reset-password", """{"email":"$e","code":"$code","newPassword":"third-long-pass-77"}""").andExpect(status().isBadRequest)
        // Sessao anterior revogada.
        mvc.postJson("/api/v1/auth/refresh", """{"refreshToken":"${l.refresh}"}""").andExpect(status().isUnauthorized)
    }

    @Test
    fun `five wrong codes lock the code even if the sixth is right`() {
        val e = email()
        verifiedLogin(e)
        val before = mailbox.mailsTo(e).size
        mvc.postJson("/api/v1/auth/forgot-password", """{"email":"$e"}""").andExpect(status().isAccepted)
        val code = codeFrom(e, seen = before)
        val wrong = if (code == "000000") "111111" else "000000"
        repeat(5) {
            mvc.postJson("/api/v1/auth/reset-password", """{"email":"$e","code":"$wrong","newPassword":"another-long-pass-9"}""").andExpect(status().isBadRequest)
        }
        mvc.postJson("/api/v1/auth/reset-password", """{"email":"$e","code":"$code","newPassword":"another-long-pass-9"}""").andExpect(status().isBadRequest)
        login(e, pw) // senha antiga continua valida
    }

    @Test
    fun `update profile, change password and delete account`() {
        val e = email()
        val l = verifiedLogin(e)
        val auth = "Bearer ${l.jwt}"

        mvc.perform(
            put("/api/v1/me").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("""{"fullName":"Ana Maria Silva","phone":"+351 931 234 567","nif":"123456789","marketingOptIn":true}"""),
        ).andExpect(status().isOk).andExpect(jsonPath("$.marketingOptIn").value(true)).andExpect(jsonPath("$.phone").value("+351931234567"))

        mvc.perform(get("/api/v1/me/export").header("Authorization", auth)).andExpect(status().isOk)
            .andExpect(jsonPath("$.profile.email").value(e))

        // Mudar senha: atual errada = 401; certa = 204 e sessoes revogadas.
        val change = { cur: String -> mvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/me/password")
                .header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                .content("""{"currentPassword":"$cur","newPassword":"changed-long-pass-5"}"""),
        ) }
        change("wrong-password-123").andExpect(status().isUnauthorized)
        change(pw).andExpect(status().isNoContent)
        mvc.postJson("/api/v1/auth/refresh", """{"refreshToken":"${l.refresh}"}""").andExpect(status().isUnauthorized)
        val l2 = login(e, "changed-long-pass-5")

        // Apagar: senha errada = 401; certa = 204, anonimiza e impede novo login.
        val del = { p: String -> mvc.perform(
            delete("/api/v1/me").header("Authorization", "Bearer ${l2.jwt}").contentType(MediaType.APPLICATION_JSON).content("""{"password":"$p"}"""),
        ) }
        del("wrong-password-123").andExpect(status().isUnauthorized)
        del("changed-long-pass-5").andExpect(status().isNoContent)
        mvc.postJson("/api/v1/auth/login", """{"email":"$e","password":"changed-long-pass-5"}""").andExpect(status().isUnauthorized)
        val row = jdbc.sql("SELECT email, full_name, phone, nif, deleted_at FROM users WHERE email LIKE 'deleted+%' AND deleted_at IS NOT NULL ORDER BY deleted_at DESC LIMIT 1")
            .query { rs, _ -> listOf(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getTimestamp(5)) }.single()
        assertTrue(row[0].toString().endsWith("@invalid.local"))
        assertNull(row[1]); assertNull(row[2]); assertNull(row[3]); assertNotNull(row[4])
        // Pode registar de novo com o mesmo email.
        register(e).andExpect(status().isAccepted)
    }
}

@AutoConfigureMockMvc
class UserIsolationTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: MockMvc

    /** Regra permanente: cada utilizador so ve o que e seu (pagamentos, carteira, videos). */
    @Test
    fun `a user only sees their own payments wallet and videos`() {
        val a = mvc.registerVerifyLogin(mailbox, "iso-a-${UUID.randomUUID()}@test.local")
        val b = mvc.registerVerifyLogin(mailbox, "iso-b-${UUID.randomUUID()}@test.local")
        val pkg = jdbc.sql("SELECT id FROM coin_packages LIMIT 1").query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        val uidA = jdbc.sql("SELECT id FROM users WHERE id IN (SELECT user_id FROM wallets) ORDER BY created_at DESC OFFSET 1 LIMIT 1")
            .query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        jdbc.sql("INSERT INTO payments (user_id, package_id, coins, amount_cents, currency, status, paid_at) VALUES (:u, :p, 100, 499, 'eur', 'PAID', now())")
            .param("u", uidA).param("p", pkg).update()

        mvc.perform(get("/api/v1/payments").header("Authorization", "Bearer $a")).andExpect(status().isOk).andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].currency").value("EUR")).andExpect(jsonPath("$[0].status").value("PAID"))
        mvc.perform(get("/api/v1/payments").header("Authorization", "Bearer $b")).andExpect(status().isOk).andExpect(jsonPath("$.length()").value(0))
        mvc.perform(get("/api/v1/generations").header("Authorization", "Bearer $b")).andExpect(status().isOk).andExpect(jsonPath("$.length()").value(0))
        mvc.perform(get("/api/v1/payments")).andExpect(status().isUnauthorized)
    }
}
