package com.motionme.ops

import com.motionme.CapturingEmailSender
import com.motionme.InMemoryObjectStorage
import com.motionme.IntegrationTestBase
import com.motionme.REGISTER_REQUIRED
import com.motionme.exception.ConflictException
import com.motionme.postJson
import com.motionme.registerVerifyLogin
import com.motionme.service.OpsAlerts
import com.sun.net.httpserver.HttpServer
import org.flywaydb.core.Flyway
import org.hamcrest.Matchers.greaterThanOrEqualTo
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.testcontainers.images.builder.Transferable
import java.net.InetSocketAddress
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.zip.GZIPInputStream
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** O Ops de ponta a ponta: porta fechada, saldo do fal com aviso, contas, trafego, erros, emails e copia que se restaura mesmo. */
@AutoConfigureMockMvc
class OpsConsoleTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: MockMvc
    @Autowired lateinit var watcher: FalAccountWatcher
    @Autowired lateinit var requests: RequestLogFilter
    @Autowired lateinit var errors: ErrorRecorder
    @Autowired lateinit var emailLog: EmailLog
    @Autowired lateinit var backups: BackupService
    @Autowired lateinit var alerts: OpsAlerts
    @Autowired lateinit var storage: InMemoryObjectStorage

    companion object {
        private const val KEY = "test-only-ops-secret-with-more-than-32-chars"
        private const val FAL_KEY = "fal-test-key-123"
        @Volatile private var balance = "42.50"
        @Volatile private var billingStatus = 200
        @Volatile private var events = "[]"
        private val seen = CopyOnWriteArrayList<Pair<String, String?>>()

        private val fal: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { ex ->
                seen += ex.requestURI.path to ex.requestHeaders.getFirst("Authorization")
                val body = when {
                    billingStatus != 200 -> """{"detail":"x"}"""
                    ex.requestURI.path.endsWith("/account/billing") -> """{"username":"u","credits":{"current_balance":$balance,"currency":"USD"}}"""
                    else -> """{"billing_events":$events,"next_cursor":null,"has_more":false}"""
                }.toByteArray()
                ex.sendResponseHeaders(billingStatus, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            start()
        }

        @JvmStatic
        @DynamicPropertySource
        fun ops(registry: DynamicPropertyRegistry) {
            registry.add("app.ops.api-secret") { KEY }
            registry.add("app.fal.api-key") { FAL_KEY }
            registry.add("app.ops.fal-billing-url") { "http://127.0.0.1:${fal.address.port}" }
        }
    }

    @BeforeEach
    fun clean() {
        balance = "42.50"; billingStatus = 200; events = "[]"
        listOf("ops_alerts", "ops_alert_events", "provider_balances", "provider_costs", "app_errors", "email_log", "backup_dumps").forEach { ownerJdbc.sql("DELETE FROM $it").update() }
    }

    private fun ops(path: String) = mvc.perform(get("/api/v1/ops$path").header("X-Ops-Key", KEY))

    private fun event(id: String, cost: String, endpoint: String = "minimax/h3-max/recast", at: Instant = Instant.now().minusSeconds(3600)) =
        """{"request_id":"$id","endpoint_id":"$endpoint","timestamp":"$at","quantity":1.5,"unit":"units","cost_total":$cost}"""

    private fun job(user: UUID, request: String?, type: String = "MOTION_TRANSFER", status: String = "SUCCEEDED", coins: Int = 65): UUID {
        val ids = listOf("PHOTO" to "image/png", "REFERENCE_VIDEO" to "video/mp4").map { (kind, mime) ->
            UUID.randomUUID().also {
                jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, :kind, :k, :m, 10, :h)")
                    .param("id", it).param("u", user).param("kind", kind).param("k", "users/$user/$it.bin").param("m", mime).param("h", "0".repeat(64)).update()
            }
        }
        val id = UUID.randomUUID()
        jdbc.sql(
            """INSERT INTO generation_jobs (id, user_id, job_type, status, photo_asset_id, reference_video_asset_id, coins_charged, provider, provider_job_id)
               VALUES (:id, :u, :t, 'PROCESSING', :p, :v, :c, 'fake', :r)""",
        ).param("id", id).param("u", user).param("t", type).param("p", ids[0]).param("v", ids[1]).param("c", coins).param("r", request).update()
        if (status != "PROCESSING") jdbc.sql("UPDATE generation_jobs SET status = :s, result_url = CASE WHEN :s = 'SUCCEEDED' THEN 'https://a.fal.media/x.mp4' END WHERE id = :id").param("s", status).param("id", id).update()
        return id
    }

    // ---------- porta ----------

    @Test
    fun `the door is closed without the key, with a wrong key and to a logged-in customer`() {
        val paths = listOf("/overview", "/fal", "/fal/balance", "/accounts", "/generators", "/traffic", "/errors", "/emails", "/backups")
        val customer = mvc.registerVerifyLogin(mailbox, "ops-${UUID.randomUUID()}@test.local")
        for (p in paths) {
            mvc.perform(get("/api/v1/ops$p")).andExpect(status().isUnauthorized)
            mvc.perform(get("/api/v1/ops$p").header("X-Ops-Key", KEY.dropLast(1))).andExpect(status().isUnauthorized)
            mvc.perform(get("/api/v1/ops$p").header("Authorization", "Bearer $customer")).andExpect(status().isUnauthorized)
            ops(p).andExpect(status().isOk).andExpect(header().string("Cache-Control", "no-store"))
        }
        mvc.perform(post("/api/v1/ops/backups").header("Authorization", "Bearer $customer")).andExpect(status().isUnauthorized)
        // E a chave do Ops nao abre as portas dos clientes.
        mvc.perform(get("/api/v1/account").header("X-Ops-Key", KEY)).andExpect(status().isUnauthorized)
    }

    // ---------- fal ----------

    @Test
    fun `fal balance is read, stored and turned into videos left, with the key only in the header`() {
        balance = "8.94"
        watcher.refreshBalance(force = true)
        ops("/fal/balance").andExpect(status().isOk)
            .andExpect(jsonPath("$.balance").value(8.94)).andExpect(jsonPath("$.currency").value("USD"))
            .andExpect(jsonPath("$.level").value("WARN")).andExpect(jsonPath("$.error").doesNotExist())
        val dupla = watcher.view().videosLeft.firstOrNull { it.jobType == "CHARACTER_REPLACE" }
        if (dupla != null) assertEquals(3, dupla.videos, "8,94 USD x 0,955 / 2,80 EUR = 3 videos no pior caso")
        assertTrue(seen.all { it.second == "Key $FAL_KEY" })
        // O mesmo valor outra vez nao cria outra linha; um valor diferente cria.
        watcher.refreshBalance(force = true)
        assertEquals(1, balances())
        balance = "7.10"; watcher.refreshBalance(force = true)
        assertEquals(2, balances())
        assertEquals(7.10, watcher.view().balance)
    }

    private fun balances() = jdbc.sql("SELECT count(*) FROM provider_balances").query { rs, _ -> rs.getInt(1) }.single()

    @Test
    fun `low balance warns once and gets louder when it becomes critical`() {
        balance = "42.50"; watcher.refreshBalance(force = true)
        assertNull(watcher.check(), "com saldo nao ha alerta")
        balance = "9.99"; watcher.refreshBalance(force = true)
        assertEquals("fal_balance_low", watcher.check())
        assertNull(watcher.check(), "nao repete dentro do prazo")
        balance = "4.99"; watcher.refreshBalance(force = true)
        assertEquals("fal_balance_critical", watcher.check())
        ops("/errors").andExpect(jsonPath("$.alerts.length()").value(2)).andExpect(jsonPath("$.alerts[0].key").value("fal_balance_critical"))
        assertNotNull(mailbox.awaitMail("ops@test.local"))
    }

    @Test
    fun `a fast spending pace counts as running out even with money left`() {
        assertEquals(BalanceLevel.OK, FalAccountWatcher.levelOf(100.0, 20.0, 10.0, 5.0))
        assertEquals(BalanceLevel.WARN, FalAccountWatcher.levelOf(100.0, 2.0, 10.0, 5.0))
        assertEquals(BalanceLevel.CRITICAL, FalAccountWatcher.levelOf(100.0, 0.5, 10.0, 5.0))
        assertEquals(BalanceLevel.CRITICAL, FalAccountWatcher.levelOf(0.0, null, 10.0, 5.0))
        assertEquals(BalanceLevel.UNKNOWN, FalAccountWatcher.levelOf(null, null, 10.0, 5.0))
    }

    @Test
    fun `a key without billing permission is reported, not hidden, and the last balance stays visible`() {
        balance = "20"; watcher.refreshBalance(force = true)
        billingStatus = 403; watcher.refreshBalance(force = true)
        ops("/fal/balance").andExpect(status().isOk).andExpect(jsonPath("$.error").value("NO_PERMISSION")).andExpect(jsonPath("$.balance").value(20.0))
        assertNull(watcher.check(), "o saldo ainda e recente: nao alarma ja")
        ownerJdbc.sql("DELETE FROM provider_balances").update()
        assertEquals("fal_balance_unreadable", watcher.check())
    }

    @Test
    fun `real cost is matched to the video and its owner, and a repeated sync never counts twice`() {
        val big = newUser(); val small = newUser()
        val r1 = "req-${UUID.randomUUID()}"; val r2 = "req-${UUID.randomUUID()}"; val r3 = "req-${UUID.randomUUID()}"
        job(big, "rc:$r1", "MOTION_TRANSFER_STD", coins = 130); job(big, r2); job(big, null, status = "FAILED"); job(small, "swap:$r3", "PERSON_SWAP", coins = 30)
        fund(big, 100)
        events = "[" + listOf(event(r1, "2.80"), event(r2, "1.10", "fal-ai/kling-video/v2.6/pro/motion-control"), event(r3, "0.47", "fal-ai/pixverse/swap"),
            event("test-outside", "0.90"), """{"request_id":"broken"}""").joinToString(",") + "]"
        assertEquals(4, watcher.syncCosts(), "o registo estragado salta-se, os outros entram")
        watcher.syncCosts()
        ops("/fal").andExpect(status().isOk)
            .andExpect(jsonPath("$.spend.last7d").value(5.27)).andExpect(jsonPath("$.outsideSiteUsd30d").value(0.90))
            .andExpect(jsonPath("$.daily.length()").value(30)).andExpect(jsonPath("$.byModel.length()").value(3))
            .andExpect(jsonPath("$.byType[?(@.jobType=='MOTION_TRANSFER_STD')].avgUsd").value(2.80))
        ops("/generators?days=7&limit=100").andExpect(status().isOk)
            .andExpect(jsonPath("$[?(@.id=='$big')].videos").value(3)).andExpect(jsonPath("$[?(@.id=='$big')].failed").value(1))
            .andExpect(jsonPath("$[?(@.id=='$big')].coins").value(195)).andExpect(jsonPath("$[?(@.id=='$big')].falUsd").value(3.90))
            .andExpect(jsonPath("$[?(@.id=='$big')].paidCents").value(499)).andExpect(jsonPath("$[?(@.id=='$small')].falUsd").value(0.47))
    }

    // ---------- contas, trafego, erros, emails ----------

    @Test
    fun `accounts split into confirmed and unconfirmed`() {
        val before = accountsNow()
        val confirmed = "ok-${UUID.randomUUID()}@test.local"; val waiting = "wait-${UUID.randomUUID()}@test.local"
        mvc.registerVerifyLogin(mailbox, confirmed)
        mvc.postJson("/api/v1/auth/register", """{"email":"$waiting","password":"a-long-enough-pass",$REGISTER_REQUIRED}""").andExpect(status().isAccepted)
        val after = accountsNow()
        assertEquals(before.first + 1, after.first); assertEquals(before.second + 1, after.second)
        ops("/accounts?filter=unconfirmed&limit=5").andExpect(jsonPath("$.accounts[0].email").value(waiting)).andExpect(jsonPath("$.accounts[0].confirmedAt").doesNotExist())
        ops("/accounts?filter=confirmed&limit=5").andExpect(jsonPath("$.accounts[0].email").value(confirmed))
        ops("/overview").andExpect(jsonPath("$.accounts.created.today", greaterThanOrEqualTo(2))).andExpect(jsonPath("$.daily.length()").value(30))
            .andExpect(jsonPath("$.daily[29].accounts", greaterThanOrEqualTo(2)))
    }

    private fun accountsNow() = jdbc.sql("SELECT count(*) FILTER (WHERE email_verified_at IS NOT NULL), count(*) FILTER (WHERE email_verified_at IS NULL) FROM users WHERE deleted_at IS NULL")
        .query { rs, _ -> rs.getLong(1) to rs.getLong(2) }.single()

    @Test
    fun `traffic keeps the route template, never the literal url, and ignores the panel itself`() {
        requests.flush(); ownerJdbc.sql("DELETE FROM request_log").update()
        val id = UUID.randomUUID()
        mvc.perform(get("/api/v1/public/share/$id-secret")); mvc.perform(get("/api/v1/pricing")).andExpect(status().isOk); mvc.perform(get("/api/v1/account?email=a@b.pt"))
        ops("/traffic"); requests.flush()
        val routes = jdbc.sql("SELECT route FROM request_log").query { rs, _ -> rs.getString(1) }.list()
        assertEquals(3, routes.size, "o proprio painel nao conta: $routes")
        assertTrue("/api/v1/pricing" in routes)
        assertTrue(routes.none { it.contains(id.toString()) || it.contains("@") }, "$routes")
        ops("/traffic?hours=24").andExpect(jsonPath("$.requests").value(3)).andExpect(jsonPath("$.clientErrors", greaterThanOrEqualTo(1)))
    }

    @Test
    fun `errors are grouped, counted per day and cleaned of personal data and keys`() {
        val log = LoggerFactory.getLogger("com.motionme.TestSource")
        errors.flush(); ownerJdbc.sql("DELETE FROM app_errors").update()
        repeat(3) { log.error("job {} failed", UUID.randomUUID(), IllegalStateException("mail maria@example.com key sk_live_abcdef123456 https://b.test/x.mp4?sig=abc")) }
        log.warn("warnings are not errors")
        alerts.raise("test_${UUID.randomUUID()}", "assunto", "corpo")
        errors.flush()
        ops("/errors").andExpect(jsonPath("$.errors.length()").value(1)).andExpect(jsonPath("$.errors[0].hits").value(3)).andExpect(jsonPath("$.errors[0].hitsToday").value(3))
            .andExpect(jsonPath("$.summary.today").value(3)).andExpect(jsonPath("$.daily[29].hits").value(3))
        val message = jdbc.sql("SELECT message FROM app_errors").query { rs, _ -> rs.getString(1) }.single()
        listOf("maria", "sk_live", "sig=abc").forEach { assertFalse(message.contains(it), message) }
    }

    @Test
    fun `emails are logged with a masked address and the reason of the failure`() {
        emailLog.record("VERIFICATION", "maria.silva@example.com", null)
        emailLog.record("VERIFICATION", "joao@example.com", "Resend responded HTTP 422 (bad joao@example.com token=abc123)")
        ops("/emails").andExpect(jsonPath("$.summary.sent24h").value(1)).andExpect(jsonPath("$.summary.failed24h").value(1)).andExpect(jsonPath("$.byKind[0].failed").value(1))
        val stored = jdbc.sql("SELECT recipient || ' ' || coalesce(error, '') FROM email_log").query { rs, _ -> rs.getString(1) }.list().joinToString()
        assertTrue(stored.contains("m***@example.com"), stored)
        listOf("maria.silva", "joao@", "abc123").forEach { assertFalse(stored.contains(it), stored) }
    }

    // ---------- copia de seguranca ----------

    @Test
    fun `the backup really restores into an empty database with psql`() {
        val user = newUser()
        fund(user, 100)
        val tricky = "Zé \\ \"aspas\"\ttab\nlinha"
        jdbc.sql("UPDATE users SET full_name = :n WHERE id = :id").param("n", tricky).param("id", user).update()
        val id = backups.begin("SCHEDULED", null)
        assertThrows<ConflictException> { backups.begin("MANUAL", null) }
        assertTrue(backups.execute(id))
        val (key, tables, rows) = jdbc.sql("SELECT storage_key, table_count, row_count FROM backup_dumps WHERE id = :id AND status = 'SUCCESS'").param("id", id)
            .query { rs, _ -> Triple(rs.getString(1), rs.getInt(2), rs.getLong(3)) }.single()
        assertTrue(tables > 15 && rows > 0)

        // Base nova, schema criado pelas migracoes, e o ficheiro corrido pelo psql verdadeiro: e o caminho do runbook.
        val db = "restore_${id.toString().take(8)}"
        ownerJdbc.sql("CREATE DATABASE $db").update()
        val url = postgres.jdbcUrl.replace("/${postgres.databaseName}", "/$db")
        Flyway.configure().dataSource(url, postgres.username, postgres.password).load().migrate()
        val sql = GZIPInputStream(storage.objects.getValue(key).inputStream()).readBytes()
        postgres.copyFileToContainer(Transferable.of(sql), "/tmp/$db.sql")
        val run = postgres.execInContainer("psql", "-q", "-U", postgres.username, "-d", db, "-f", "/tmp/$db.sql")
        assertEquals(0, run.exitCode, run.stderr)

        fun query(q: String) = postgres.execInContainer("psql", "-U", postgres.username, "-d", db, "-Atc", q).stdout.trim()
        assertEquals("100", query("SELECT balance FROM wallets WHERE user_id = '$user'"))
        assertEquals("1", query("SELECT count(*) FROM ledger_entries WHERE user_id = '$user'"))
        assertEquals(tricky, query("SELECT full_name FROM users WHERE id = '$user'"))
        assertEquals(jdbc.sql("SELECT count(*) FROM users").query { rs, _ -> rs.getString(1) }.single(), query("SELECT count(*) FROM users"))
        // As protecoes voltam a valer: o ledger restaurado continua a recusar alteracoes.
        assertTrue(postgres.execInContainer("psql", "-U", postgres.username, "-d", db, "-c", "UPDATE ledger_entries SET amount = 1").stderr.contains("append-only"))

        ops("/backups").andExpect(jsonPath("$[0].status").value("SUCCESS"))
        ops("/backups/$id/download").andExpect(status().isOk).andExpect(jsonPath("$.url").value("memory://$key"))
        ops("/backups/${UUID.randomUUID()}/download").andExpect(status().isNotFound)
    }

    @Test
    fun `old backups are pruned but the three newest good ones always stay`() {
        val ids = (1..5).map { n ->
            UUID.randomUUID().also {
                storage.objects["ops/backups/$it"] = ByteArray(1)
                jdbc.sql("INSERT INTO backup_dumps (id, file_name, storage_key, status, trigger_type, started_at) VALUES (:id, 'x', :k, 'SUCCESS', 'SCHEDULED', now() - make_interval(days => :d))")
                    .param("id", it).param("k", "ops/backups/$it").param("d", 40 + n).update()
            }
        }
        backups.prune()
        assertEquals(listOf(true, true, true, false, false), ids.map { storage.objects.containsKey("ops/backups/$it") })
    }
}
