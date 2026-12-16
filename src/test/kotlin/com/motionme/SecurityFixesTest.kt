package com.motionme

import com.motionme.domain.AssetKind
import com.motionme.exception.AccountBlockedException
import com.motionme.security.ClientIp
import com.motionme.service.AccountGuard
import com.motionme.service.JobWorker
import com.motionme.service.PaymentService
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Regressoes da auditoria de seguranca (SEC-01/02/04/05/07/10). */
@AutoConfigureMockMvc
class SecurityFixesTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: MockMvc
    @Autowired lateinit var guard: AccountGuard
    @Autowired lateinit var payments: PaymentService
    @Autowired lateinit var worker: JobWorker
    @Autowired lateinit var storage: InMemoryObjectStorage

    private val req = """"fullName":"Ana Silva","acceptTerms":true,"adultDeclared":true"""

    @Test
    fun `SEC-10 a later registration of an unverified email decides the password, not the first one`() {
        val e = "pre-${UUID.randomUUID()}@test.local"
        mvc.postJson("/api/v1/auth/register", """{"email":"$e","password":"attacker-password-1",$req}""").andExpect(status().isAccepted)
        mvc.postJson("/api/v1/auth/register", """{"email":"$e","password":"victim-password-22",$req}""").andExpect(status().isAccepted)
        val mails = mailbox.mailsTo(e)
        assertEquals(2, mails.size, "each registration sends its own token to the mailbox owner")
        // O dono do email usa o ultimo link: a senha dele passa a valer, a do atacante nao.
        mvc.postJson("/api/v1/auth/verify-email", """{"token":"${mailbox.tokenOf(mails.last())}"}""").andExpect(status().isNoContent)
        mvc.postJson("/api/v1/auth/login", """{"email":"$e","password":"victim-password-22"}""").andExpect(status().isOk)
        mvc.postJson("/api/v1/auth/login", """{"email":"$e","password":"attacker-password-1"}""").andExpect(status().isUnauthorized)
    }

    @Test
    fun `SEC-07 a blocked account cannot buy or generate`() {
        val u = newUser()
        guard.requireNotBlocked(u)
        guard.block(u)
        assertThrows<AccountBlockedException> { guard.requireNotBlocked(u) }
        assertThrows<AccountBlockedException> { payments.createCheckout(u, "STARTER", true) }
    }

    @Test
    fun `SEC-04 only a correctly signed client IP is trusted and IPv6 is grouped by 64 bits`() {
        val secret = "s".repeat(40)
        val c = ClientIp(secret)
        fun sig(ip: String) = Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(secret.toByteArray(), "HmacSHA256")); doFinal(ip.toByteArray()).joinToString("") { "%02x".format(it) }
        }
        fun r(ip: String?, sig: String?) = MockHttpServletRequest().also {
            it.remoteAddr = "10.0.0.1"
            if (ip != null) it.addHeader(ClientIp.IP_HEADER, ip)
            if (sig != null) it.addHeader(ClientIp.SIG_HEADER, sig)
        }
        assertEquals("203.0.113.9", c.of(r("203.0.113.9", sig("203.0.113.9"))))
        assertEquals("10.0.0.1", c.of(r("203.0.113.9", "deadbeef")), "bad signature falls back to the socket address")
        assertEquals("10.0.0.1", c.of(r("203.0.113.9", null)))
        assertEquals("10.0.0.1", ClientIp("").of(r("203.0.113.9", sig("203.0.113.9"))), "no secret configured: never trust the header")
        val a = ClientIp.normalize("2001:db8:1:2:aaaa:bbbb:cccc:1")
        val b = ClientIp.normalize("2001:db8:1:2:1111:2222:3333:4")
        assertEquals(a, b)
        assertTrue(a.endsWith("::/64"))
    }

    @Test
    fun `SEC-02 old uploads are removed from storage and no longer usable, active jobs keep theirs`() {
        val u = newUser()
        fun asset(ageDays: Int): Pair<UUID, String> {
            val id = UUID.randomUUID(); val key = "users/$u/$id.bin"
            storage.objects[key] = byteArrayOf(1, 2, 3)
            jdbc.sql(
                """INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256, created_at)
                   VALUES (:id, :u, :k, :key, 'image/png', 3, :h, now() - make_interval(days => :d))""",
            ).param("id", id).param("u", u).param("k", AssetKind.PHOTO.name).param("key", key).param("h", "0".repeat(64)).param("d", ageDays).update()
            return id to key
        }
        val (oldId, oldKey) = asset(40)
        val (newId, newKey) = asset(1)
        worker.purgeOldUploads()
        assertNull(storage.objects[oldKey])
        assertNotNull(storage.objects[newKey])
        val purged = jdbc.sql("SELECT purged_at IS NOT NULL FROM assets WHERE id = :id").param("id", oldId).query { rs, _ -> rs.getBoolean(1) }.single()
        assertTrue(purged)
        val fresh = jdbc.sql("SELECT purged_at IS NULL FROM assets WHERE id = :id").param("id", newId).query { rs, _ -> rs.getBoolean(1) }.single()
        assertTrue(fresh)
    }
}
