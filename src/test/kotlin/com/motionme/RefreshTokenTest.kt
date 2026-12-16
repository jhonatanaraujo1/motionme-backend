package com.motionme

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@AutoConfigureMockMvc
class RefreshTokenTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: MockMvc

    private data class Tokens(val access: String, val refresh: String)

    private fun field(body: String, name: String) = body.substringAfter("\"$name\":\"").substringBefore("\"")

    private fun login(): Pair<Tokens, String> {
        val email = "rt-${UUID.randomUUID()}@test.local"
        mvc.registerVerifyLogin(mailbox, email)
        val body = mvc.postJson("/api/v1/auth/login", """{"email":"$email","password":"a-long-enough-pass"}""")
            .andExpect(status().isOk).andExpect(jsonPath("$.expiresInSeconds").value(300)).andReturn().response.contentAsString
        return Tokens(field(body, "token"), field(body, "refreshToken")) to email
    }

    private fun refresh(token: String) = mvc.postJson("/api/v1/auth/refresh", """{"refreshToken":"$token"}""")

    private fun rotate(token: String): Tokens {
        val body = refresh(token).andExpect(status().isOk).andReturn().response.contentAsString
        return Tokens(field(body, "token"), field(body, "refreshToken"))
    }

    private fun walletOk(access: String) =
        mvc.perform(get("/api/v1/wallet").header("Authorization", "Bearer $access")).andExpect(status().isOk)

    @Test
    fun `refresh rotates the token and the new access token works`() {
        val (t0, _) = login()
        val t1 = rotate(t0.refresh)
        assertNotEquals(t0.refresh, t1.refresh)
        walletOk(t1.access)
        val t2 = rotate(t1.refresh)
        walletOk(t2.access)
    }

    @Test
    fun `reusing a consumed refresh token revokes the whole family`() {
        val (t0, _) = login()
        val t1 = rotate(t0.refresh)
        refresh(t0.refresh).andExpect(status().isUnauthorized) // replay do token antigo
        refresh(t1.refresh).andExpect(status().isUnauthorized) // o token novo tambem foi revogado
    }

    @Test
    fun `logout revokes the session and is idempotent`() {
        val (t0, _) = login()
        val t1 = rotate(t0.refresh)
        mvc.postJson("/api/v1/auth/logout", """{"refreshToken":"${t1.refresh}"}""").andExpect(status().isNoContent)
        refresh(t1.refresh).andExpect(status().isUnauthorized)
        mvc.postJson("/api/v1/auth/logout", """{"refreshToken":"${t1.refresh}"}""").andExpect(status().isNoContent)
        mvc.postJson("/api/v1/auth/logout", """{"refreshToken":"${"A".repeat(43)}"}""").andExpect(status().isNoContent)
    }

    @Test
    fun `sessions are independent per login`() {
        val (a, email) = login()
        val b = field(
            mvc.postJson("/api/v1/auth/login", """{"email":"$email","password":"a-long-enough-pass"}""").andReturn().response.contentAsString,
            "refreshToken",
        )
        mvc.postJson("/api/v1/auth/logout", """{"refreshToken":"${a.refresh}"}""").andExpect(status().isNoContent)
        rotate(b) // o outro dispositivo continua logado
    }

    @Test
    fun `garbage, malformed and unknown tokens get the same 401`() {
        for (t in listOf("x", "A".repeat(43), "A".repeat(44), "../../etc/passwd", "a b")) refresh(t).andExpect(status().isUnauthorized)
        mvc.postJson("/api/v1/auth/refresh", """{}""").andExpect(status().isBadRequest)
        mvc.postJson("/api/v1/auth/refresh", """{"refreshToken":"${"A".repeat(500)}"}""").andExpect(status().isBadRequest)
    }

    @Test
    fun `idle expiry and the absolute family cap are enforced`() {
        val (t0, _) = login()
        val t1 = rotate(t0.refresh)
        jdbc.sql("UPDATE refresh_tokens SET expires_at = now() - interval '1 minute' WHERE used_at IS NULL AND token_hash = encode(sha256(convert_to(:t,'UTF8')),'hex')")
            .param("t", t1.refresh).update()
        refresh(t1.refresh).andExpect(status().isUnauthorized)

        val (c0, _) = login()
        jdbc.sql("UPDATE refresh_tokens SET family_expires_at = now() - interval '1 minute' WHERE token_hash = encode(sha256(convert_to(:t,'UTF8')),'hex')")
            .param("t", c0.refresh).update()
        refresh(c0.refresh).andExpect(status().isUnauthorized)
    }

    @Test
    fun `new token never outlives the family cap`() {
        val (t0, _) = login()
        jdbc.sql("UPDATE refresh_tokens SET family_expires_at = now() + interval '1 day' WHERE token_hash = encode(sha256(convert_to(:t,'UTF8')),'hex')")
            .param("t", t0.refresh).update()
        val t1 = rotate(t0.refresh)
        val ok = jdbc.sql("SELECT expires_at <= family_expires_at AND expires_at < now() + interval '2 days' FROM refresh_tokens WHERE token_hash = encode(sha256(convert_to(:t,'UTF8')),'hex')")
            .param("t", t1.refresh).query { rs, _ -> rs.getBoolean(1) }.single()
        assertTrue(ok)
    }

    @Test
    fun `only the hash is stored`() {
        val (t0, _) = login()
        val raw = jdbc.sql("SELECT count(*) FROM refresh_tokens WHERE token_hash = :t").param("t", t0.refresh).query { rs, _ -> rs.getLong(1) }.single()
        assertEquals(0, raw)
    }

    @Test
    fun `concurrent refresh with the same token succeeds exactly once`() {
        val (t0, _) = login()
        // Isolamento: o limite por IP (10/min, janela fixa) e partilhado com os testes anteriores da classe; sem isto os 8 pedidos
        // simultaneos podiam receber 429 consoante o instante em que a janela vira (flake, nao falha do refresh).
        jdbc.sql("DELETE FROM rate_limits").update()
        val results = run {
            val pool = java.util.concurrent.Executors.newFixedThreadPool(8)
            try {
                (1..8).map { pool.submit<Int> { refresh(t0.refresh).andReturn().response.status } }.map { it.get() }
            } finally { pool.shutdown() }
        }
        assertEquals(1, results.count { it == 200 }, "exactly one winner: $results")
        assertTrue(results.all { it == 200 || it == 401 }, "unexpected status in $results")
    }
}
