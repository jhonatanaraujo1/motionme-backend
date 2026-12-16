package com.motionme

import com.motionme.security.RateLimitFilter
import com.motionme.security.RateLimitStore
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class RateLimitStoreTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: org.springframework.test.web.servlet.MockMvc
    @Autowired lateinit var store: RateLimitStore

    private fun key() = "t:${UUID.randomUUID()}"

    @Test
    fun `hits count up inside the window and current does not count`() {
        val k = key()
        assertEquals(0, store.current(k, 60))
        assertEquals(1, store.hit(k, 60)); assertEquals(2, store.hit(k, 60)); assertEquals(3, store.hit(k, 60))
        assertEquals(3, store.current(k, 60))
        assertEquals(3, store.current(k, 60))
    }

    @Test
    fun `concurrent hits never lose an update - counts are exactly 1 to N`() {
        val k = key(); val n = 40
        val pool = Executors.newFixedThreadPool(16)
        val counts = try { (1..n).map { pool.submit<Int> { store.hit(k, 60) } }.map { it.get() } } finally { pool.shutdown() }
        assertEquals((1..n).toList(), counts.sorted())
        assertEquals(n, store.current(k, 60))
    }

    @Test
    fun `window rolls over and reset clears`() {
        val k = key()
        repeat(3) { store.hit(k, 1) }
        Thread.sleep(2100)
        assertEquals(0, store.current(k, 1), "old window must not count")
        assertEquals(1, store.hit(k, 1), "first hit of a new window restarts at 1")
        store.reset(k)
        assertEquals(0, store.current(k, 60))
    }

    @Test
    fun `two app instances share the same counters - state lives in the database`() {
        // Replicas diferentes = outros objetos sobre o MESMO banco; aqui duas instancias do filtro, uma contagem so.
        val a = RateLimitFilter(store, perMinute = 3); val b = RateLimitFilter(store, perMinute = 3)
        val ip = "10.99.${(1..250).random()}.${(1..250).random()}"
        fun call(f: RateLimitFilter): Int {
            val req = MockHttpServletRequest("POST", "/api/v1/auth/login").apply { remoteAddr = ip; requestURI = "/api/v1/auth/login" }
            val res = MockHttpServletResponse(); f.doFilter(req, res, MockFilterChain()); return res.status
        }
        assertEquals(listOf(200, 200, 200, 429, 429), listOf(call(a), call(b), call(a), call(b), call(a)))
    }

    @Test
    fun `filter fails closed with 503 when the counter store is down`() {
        val broken = Mockito.mock(RateLimitStore::class.java)
        Mockito.`when`(broken.hit(Mockito.anyString(), Mockito.anyLong())).thenThrow(RuntimeException("db down"))
        val req = MockHttpServletRequest("POST", "/api/v1/auth/login").apply { requestURI = "/api/v1/auth/login" }
        val res = MockHttpServletResponse(); val chain = MockFilterChain()
        RateLimitFilter(broken).doFilter(req, res, chain)
        assertEquals(503, res.status)
        assertNull(chain.request, "request must NOT reach the controller when the limiter cannot count")
    }

    @Test
    fun `login lockout is persisted without the e-mail in clear text`() {
        val email = "Persist-${UUID.randomUUID()}@Test.Local"
        repeat(2) { mvc.postJson("/api/v1/auth/login", """{"email":"$email","password":"wrong-password-123"}""") }
        val keys = jdbc.sql("SELECT key FROM rate_limits WHERE key LIKE 'login:%'").query { rs, _ -> rs.getString(1) }.list()
        assertTrue(keys.isNotEmpty())
        assertTrue(keys.none { it.contains("persist", ignoreCase = true) || it.contains("@") }, "no plain e-mail in keys: $keys")
        val hits = jdbc.sql("SELECT max(hits) FROM rate_limits WHERE key LIKE 'login:%'").query { rs, _ -> rs.getInt(1) }.single()
        assertEquals(2, hits)
    }

}
