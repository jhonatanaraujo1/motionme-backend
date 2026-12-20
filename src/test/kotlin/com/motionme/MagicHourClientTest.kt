package com.motionme

import com.motionme.config.AppProperties
import com.motionme.provider.MagicHourClient
import com.motionme.provider.PersonTarget
import com.motionme.provider.ProviderRequest
import com.motionme.provider.ProviderStatus
import com.motionme.domain.JobType
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** O cliente da Magic Hour contra um servidor local falso: nenhum teste toca na rede nem gasta creditos. */
class MagicHourClientTest {
    private class Seen(val method: String, val path: String, val auth: String?, val idem: String?, val body: String)

    private lateinit var server: HttpServer
    private val seen = CopyOnWriteArrayList<Seen>()
    @Volatile private var createStatus = 200
    @Volatile private var createBody = """{"id":"proj-123","credits_charged":360}"""
    @Volatile private var detailsStatus = 200
    @Volatile private var detailsBody = """{"id":"proj-123","status":"queued"}"""

    @BeforeEach
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            val body = String(ex.requestBody.readAllBytes())
            seen += Seen(ex.requestMethod, ex.requestURI.path, ex.requestHeaders.getFirst("Authorization"), ex.requestHeaders.getFirst("Idempotency-Key"), body)
            val (status, payload) = if (ex.requestMethod == "POST") createStatus to createBody else detailsStatus to detailsBody
            val bytes = payload.toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(status, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        server.start()
    }

    @AfterEach
    fun stop() = server.stop(0)

    private fun client(hosts: List<String> = listOf("d28dkohlqf5vwj.cloudfront.net"), baseUrl: String = "http://127.0.0.1:${server.address.port}"): MagicHourClient {
        val unsafe = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe
        val p = unsafe.allocateInstance(AppProperties::class.java) as AppProperties
        AppProperties::class.java.getDeclaredField("magicHour").apply { isAccessible = true }
            .set(p, AppProperties.MagicHour(apiKey = "mh-test-key-123", baseUrl = baseUrl, resultHosts = hosts))
        return MagicHourClient(p)
    }

    private fun request(job: UUID = UUID.randomUUID(), seconds: Double = 1.03, duration: Int? = 8) = ProviderRequest(
        job, JobType.CHARACTER_REPLACE, "https://bucket.test/photo.jpg?sig=1", "https://bucket.test/trend.mp4?sig=2", null, null,
        target = PersonTarget(412, 655, seconds), durationSeconds = duration,
    )

    @Test
    fun `submit posts the documented request with the key, the idempotency key and the chosen person`() {
        val job = UUID.randomUUID()
        val id = client().submit(request(job))
        assertEquals("proj-123", id)
        val s = seen.single()
        assertEquals("POST", s.method)
        assertEquals("/v1/character-replace", s.path)
        assertEquals("Bearer mh-test-key-123", s.auth)
        assertEquals(job.toString(), s.idem, "repetir o pedido nunca pode cobrar duas vezes")
        for (part in listOf(
            "\"model\":\"minimax-h3\"", "\"resolution\":\"720p\"", "\"start_seconds\":0", "\"end_seconds\":8",
            "\"video_file_path\":\"https://bucket.test/trend.mp4?sig=2\"", "\"image_file_path\":\"https://bucket.test/photo.jpg?sig=1\"",
            "\"mode\":\"replace\"", "\"selection_mode\":\"point\"", "\"position_x\":412", "\"position_y\":655", "\"time_seconds\":1.03",
        )) assertTrue(part in s.body, "missing $part in ${s.body}")
    }

    @Test
    fun `the clip end follows the trend length and the point is always inside the clip`() {
        client().submit(request(seconds = 99.0, duration = 6))
        val body = seen.single().body
        assertTrue("\"end_seconds\":6" in body, body)
        assertTrue("\"time_seconds\":5.9" in body, "ponto fora do clip tem de ser trazido para dentro: $body")
    }

    @Test
    fun `submit without a target person is refused before any request`() {
        assertThrows<IllegalArgumentException> { client().submit(request().copy(target = null)) }
        assertTrue(seen.isEmpty())
    }

    @Test
    fun `a rejected submit throws without leaking the api key and the job is refunded upstream`() {
        createStatus = 402
        createBody = """{"error":"insufficient credits"}"""
        val e = assertThrows<IllegalStateException> { client().submit(request()) }
        assertTrue("402" in e.message!!)
        assertFalse("mh-test-key" in e.message!!)
    }

    @Test
    fun `a response without an id is an error, not a silent success`() {
        createBody = """{"credits_charged":10}"""
        assertThrows<IllegalStateException> { client().submit(request()) }
    }

    @Test
    fun `queued and rendering keep waiting`() {
        for (st in listOf("queued", "rendering", "draft")) {
            detailsBody = """{"id":"proj-123","status":"$st"}"""
            assertEquals(ProviderStatus.Processing, client().poll("proj-123"), st)
        }
        assertEquals("/v1/video-projects/proj-123", seen.last().path)
    }

    @Test
    fun `complete returns the download link only from an allowed https host`() {
        detailsBody = """{"id":"proj-123","status":"complete","credits_charged":360,"downloads":[{"url":"https://d28dkohlqf5vwj.cloudfront.net/out/a.mp4","expires_at":"2099-01-01T00:00:00Z"}]}"""
        assertEquals(ProviderStatus.Succeeded("https://d28dkohlqf5vwj.cloudfront.net/out/a.mp4"), client().poll("proj-123"))
        for (bad in listOf("https://evil.example.com/a.mp4", "http://d28dkohlqf5vwj.cloudfront.net/a.mp4", "https://d28dkohlqf5vwj.cloudfront.net.evil.com/a.mp4", "https://169.254.169.254/x")) {
            detailsBody = """{"id":"proj-123","status":"complete","downloads":[{"url":"$bad"}]}"""
            assertEquals(ProviderStatus.Failed("provider_no_video"), client().poll("proj-123"), bad)
        }
        detailsBody = """{"id":"proj-123","status":"complete","downloads":[]}"""
        assertEquals(ProviderStatus.Failed("provider_no_video"), client().poll("proj-123"))
    }

    @Test
    fun `error, canceled and unknown statuses fail so the coins are refunded`() {
        detailsBody = """{"id":"proj-123","status":"error","error":{"code":"no_person_found","message":"x"}}"""
        assertEquals(ProviderStatus.Failed("provider_error_no_person_found"), client().poll("proj-123"))
        detailsBody = """{"id":"proj-123","status":"canceled"}"""
        assertEquals(ProviderStatus.Failed("provider_canceled"), client().poll("proj-123"))
        detailsBody = """{"id":"proj-123","status":"banana"}"""
        assertEquals(ProviderStatus.Failed("provider_unknown_status"), client().poll("proj-123"))
    }

    @Test
    fun `a permanent http error fails the job but a server error is retried`() {
        detailsStatus = 404; detailsBody = """{"error":"not found"}"""
        assertEquals(ProviderStatus.Failed("provider_error_404"), client().poll("proj-123"))
        detailsStatus = 500
        assertThrows<Exception> { client().poll("proj-123") }
        detailsStatus = 429
        assertThrows<Exception> { client().poll("proj-123") }
    }

    @Test
    fun `the key is only ever sent over https or to a local test server`() {
        assertThrows<IllegalArgumentException> { client(baseUrl = "http://api.magichour.ai") }
        assertThrows<IllegalArgumentException> { client(baseUrl = "http://evil.example.com") }
        client(baseUrl = "https://api.magichour.ai")
    }
}
