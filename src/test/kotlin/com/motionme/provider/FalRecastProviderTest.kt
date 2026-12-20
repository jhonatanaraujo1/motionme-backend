package com.motionme.provider

import com.motionme.config.AppProperties
import com.motionme.domain.JobType
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.support.StaticListableBeanFactory
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A "escolha de pessoa" pelo H3 Max Recast da fal, contra um servidor local falso: nenhum teste toca na rede,
 * usa a chave real ou gasta um cêntimo. Verifica o que o código promete: a rota, o prefixo, o teto e os travões.
 */
class FalRecastProviderTest {
    private class Seen(val method: String, val path: String, val auth: String?, val body: String)

    private lateinit var server: HttpServer
    private val seen = CopyOnWriteArrayList<Seen>()
    @Volatile private var submitBody = """{"request_id":"abc-123","status":"IN_QUEUE"}"""
    @Volatile private var statusBody = """{"status":"IN_PROGRESS"}"""
    @Volatile private var resultBody = """{"video":{"url":"https://v3b.fal.media/files/x/out.mp4"},"seed":7}"""
    @Volatile private var failStatus = 0

    @BeforeEach
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            val body = String(ex.requestBody.readAllBytes())
            seen += Seen(ex.requestMethod, ex.requestURI.path, ex.requestHeaders.getFirst("Authorization"), body)
            val path = ex.requestURI.path
            val (status, payload) = when {
                failStatus != 0 -> failStatus to """{"detail":"x"}"""
                ex.requestMethod == "POST" -> 200 to submitBody
                path.endsWith("/status") -> 200 to statusBody
                else -> 200 to resultBody
            }
            val bytes = payload.toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(status, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        server.start()
    }

    @AfterEach
    fun stop() = server.stop(0)

    private fun provider(
        engine: AppProperties.PersonPick.Engine = AppProperties.PersonPick.Engine.FAL,
        resolution: String = "768P",
        cap: Int = 10,
        baseUrl: String = "http://127.0.0.1:${server.address.port}",
    ): FalVideoProvider {
        val unsafe = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe
        val p = unsafe.allocateInstance(AppProperties::class.java) as AppProperties
        fun set(name: String, value: Any) = AppProperties::class.java.getDeclaredField(name).apply { isAccessible = true }.set(p, value)
        set("fal", AppProperties.Fal(apiKey = "fal-test-key-123", recastResolution = resolution, maxSubmitsPerHour = cap, baseUrl = baseUrl))
        set("personPick", AppProperties.PersonPick(engine))
        // Sem MagicHourClient registado: o ObjectProvider devolve nulo, como em producao sem MAGICHOUR_API_KEY.
        return FalVideoProvider(p, StaticListableBeanFactory().getBeanProvider(MagicHourClient::class.java))
    }

    private fun request(seconds: Int? = 8, description: String? = null, type: JobType = JobType.CHARACTER_REPLACE) = ProviderRequest(
        UUID.randomUUID(), type, "https://bucket.test/photo.jpg?sig=1", "https://bucket.test/trend.mp4?sig=2", null, null,
        target = PersonTarget(412, 655, 1.0, description), durationSeconds = seconds,
    )

    @Test
    fun `the fal engine is the default and is available without any extra key`() {
        assertTrue(provider().supportsPersonPick)
        assertFalse(provider(engine = AppProperties.PersonPick.Engine.OFF).supportsPersonPick)
        assertFalse(provider(engine = AppProperties.PersonPick.Engine.MAGICHOUR).supportsPersonPick, "Magic Hour sem chave nao serve")
    }

    @Test
    fun `submit posts the recast body to the h3 max route with the key and tags the id`() {
        val id = provider().submit(request(seconds = 8))
        assertEquals("rc:abc-123", id)
        val s = seen.single()
        assertEquals("POST", s.method)
        assertEquals("/minimax/h3-max/recast", s.path)
        assertEquals("Key fal-test-key-123", s.auth)
        for (part in listOf(
            "\"video_url\":\"https://bucket.test/trend.mp4?sig=2\"", "\"reference_image_urls\":[\"https://bucket.test/photo.jpg?sig=1\"]",
            "\"resolution\":\"768P\"", "\"enable_safety_checker\":true",
        )) assertTrue(part in s.body, "faltou $part em ${s.body}")
        assertFalse("prompt" in s.body, "uma so pessoa: sem texto")
    }

    @Test
    fun `a described person sends the english prompt that keeps the others`() {
        provider().submit(request(description = "the man in the t-shirt standing on the right"))
        val body = seen.single().body
        assertTrue("the man in the t-shirt standing on the right" in body, body)
        assertTrue("Keep every other person exactly as in the original video." in body, body)
    }

    @Test
    fun `the resolution comes from the config`() {
        provider(resolution = "1080P").submit(request())
        assertTrue("\"resolution\":\"1080P\"" in seen.single().body)
    }

    @Test
    fun `an unsupported resolution fails at startup, not at the first paid call`() {
        assertThrows<IllegalArgumentException> { provider(resolution = "4K") }
    }

    @Test
    fun `a clip outside 5 to 30 seconds is refused before anything is sent or counted`() {
        val p = provider(cap = 1)
        assertThrows<IllegalStateException> { p.submit(request(seconds = 4)) }
        assertThrows<IllegalStateException> { p.submit(request(seconds = 31)) }
        assertThrows<IllegalStateException> { p.submit(request(seconds = null)) }
        assertTrue(seen.isEmpty(), "nada saiu para a fal")
        // O teto de 1 por hora nao foi gasto pelos pedidos invalidos: o primeiro valido ainda passa.
        assertEquals("rc:abc-123", p.submit(request(seconds = 5)))
    }

    @Test
    fun `the hourly cap also bounds person picks`() {
        val p = provider(cap = 1)
        p.submit(request())
        assertThrows<IllegalStateException> { p.submit(request()) }
        assertEquals(1, seen.count { it.method == "POST" })
    }

    @Test
    fun `switched off, the engine refuses and sends nothing`() {
        assertThrows<IllegalStateException> { provider(engine = AppProperties.PersonPick.Engine.OFF).submit(request()) }
        assertTrue(seen.isEmpty())
    }

    @Test
    fun `magic hour engine without a key refuses and sends nothing`() {
        assertThrows<IllegalStateException> { provider(engine = AppProperties.PersonPick.Engine.MAGICHOUR).submit(request()) }
        assertTrue(seen.isEmpty())
    }

    @Test
    fun `a rejected submit is a clean failure so the coins are refunded`() {
        failStatus = 422
        val e = assertThrows<IllegalStateException> { provider().submit(request()) }
        assertTrue("422" in e.message.orEmpty())
        assertFalse("fal-test-key" in e.message.orEmpty(), "a chave nunca vai para mensagens")
    }

    @Test
    fun `a missing or odd request id is refused`() {
        submitBody = """{"status":"IN_QUEUE"}"""
        assertThrows<IllegalStateException> { provider().submit(request()) }
        submitBody = """{"request_id":"../../etc"}"""
        assertThrows<IllegalArgumentException> { provider().submit(request()) }
    }

    @Test
    fun `poll asks the h3 max queue and succeeds with the fal cdn video`() {
        val p = provider()
        assertEquals(ProviderStatus.Processing, p.poll("rc:abc-123"))
        statusBody = """{"status":"COMPLETED"}"""
        val done = p.poll("rc:abc-123")
        assertEquals(ProviderStatus.Succeeded("https://v3b.fal.media/files/x/out.mp4"), done)
        assertEquals(
            listOf("/minimax/h3-max/requests/abc-123/status", "/minimax/h3-max/requests/abc-123/status", "/minimax/h3-max/requests/abc-123"),
            seen.map { it.path },
        )
    }

    @Test
    fun `a result outside the fal cdn is not accepted`() {
        statusBody = """{"status":"COMPLETED"}"""
        resultBody = """{"video":{"url":"https://evil.example.com/out.mp4"}}"""
        assertEquals(ProviderStatus.Failed("provider_no_video"), provider().poll("rc:abc-123"))
        resultBody = """{"video":{"url":"http://v3b.fal.media/out.mp4"}}"""
        assertEquals(ProviderStatus.Failed("provider_no_video"), provider().poll("rc:abc-123"))
    }

    @Test
    fun `a refused result such as the safety filter is a permanent failure`() {
        statusBody = """{"status":"COMPLETED"}"""
        val p = provider()
        failStatus = 422
        val status = p.poll("rc:abc-123")
        assertTrue(status is ProviderStatus.Failed, status.toString())
    }

    @Test
    fun `other modes keep their own routes and ids untouched`() {
        val p = provider()
        statusBody = """{"status":"COMPLETED"}"""
        p.poll("swap:s-1")
        p.poll("kling-old-id")
        assertEquals(
            listOf("/fal-ai/pixverse/requests/s-1/status", "/fal-ai/pixverse/requests/s-1", "/fal-ai/kling-video/requests/kling-old-id/status", "/fal-ai/kling-video/requests/kling-old-id"),
            seen.map { it.path },
        )
    }

    @Test
    fun `the key is only ever sent to https or the local test server`() {
        assertThrows<IllegalArgumentException> { provider(baseUrl = "http://evil.example.com") }
        assertThrows<IllegalArgumentException> { provider(baseUrl = "ftp://queue.fal.run") }
        provider(baseUrl = "https://queue.fal.run")
    }

    private fun many(n: Int) = ProviderRequest(
        UUID.randomUUID(), JobType.CHARACTER_REPLACE, "https://bucket.test/p1.jpg", "https://bucket.test/trend.mp4", null, null,
        target = PersonTarget(1, 1, 1.0, "man $n"), durationSeconds = 8,
        replacements = (1..n).map { PersonReplacement("https://bucket.test/p$it.jpg", PersonTarget(1, 1, 1.0, "the man number $it", it)) },
        peopleInTrend = n,
    )

    @Test
    fun `two people go as two reference photos in one single paid request`() {
        provider().submit(many(2))
        val post = seen.single { it.method == "POST" }
        assertTrue("\"reference_image_urls\":[\"https://bucket.test/p1.jpg\",\"https://bucket.test/p2.jpg\"]" in post.body, post.body)
        assertTrue("reference image 1" in post.body && "reference image 2" in post.body, post.body)
    }

    @Test
    fun `more than four people is refused before anything is sent or counted`() {
        val p = provider(cap = 1)
        assertThrows<IllegalStateException> { p.submit(many(5)) }
        assertTrue(seen.isEmpty())
        assertEquals("rc:abc-123", p.submit(many(4)))
    }

    @Test
    fun `the number of people a provider takes depends on the engine`() {
        assertEquals(4, provider().maxPersonReplacements)
        assertEquals(1, provider(engine = AppProperties.PersonPick.Engine.MAGICHOUR).maxPersonReplacements)
    }
}
