package com.motionme

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID

@AutoConfigureMockMvc
class AuthAndSecurityTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: MockMvc

    @Test
    fun `protected routes require a token`() {
        mvc.perform(get("/api/v1/wallet")).andExpect(status().isUnauthorized)
        mvc.perform(get("/api/v1/wallet").header("Authorization", "Bearer garbage")).andExpect(status().isUnauthorized)
    }

    @Test
    fun `register, verify, login, then read wallet with zero balance`() {
        val email = "u-${UUID.randomUUID()}@test.local"
        val token = mvc.registerVerifyLogin(mailbox, email)
        mvc.perform(get("/api/v1/wallet").header("Authorization", "Bearer $token"))
            .andExpect(status().isOk).andExpect(jsonPath("$.balance").value(0))
        mvc.postJson("/api/v1/auth/login", """{"email":"$email","password":"wrong-password-here"}""")
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `weak password and malformed email are rejected`() {
        mvc.postJson("/api/v1/auth/register", """{"email":"nope","password":"short"}""").andExpect(status().isBadRequest)
    }

    @Test
    fun `security headers are present`() {
        mvc.perform(get("/api/v1/wallet"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(header().string("X-Frame-Options", "DENY"))
    }
}
