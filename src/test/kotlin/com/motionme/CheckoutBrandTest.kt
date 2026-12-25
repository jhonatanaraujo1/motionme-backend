package com.motionme

import com.motionme.config.AppProperties
import com.motionme.exception.ExternalServiceException
import com.motionme.service.BRANDING_API_VERSION
import com.motionme.service.PaymentService
import com.stripe.Stripe
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** A pagina de pagamento mostra o nome da app, e um nome recusado pelo Stripe nunca impede uma compra. Stripe simulado em 127.0.0.1. */
class CheckoutBrandTest : IntegrationTestBase() {
    private data class Call(val version: String?, val key: String?, val form: Map<String, String>) {
        val brand get() = form["branding_settings[display_name]"]
    }

    @Autowired lateinit var payments: PaymentService
    @Autowired lateinit var props: AppProperties

    private val calls = CopyOnWriteArrayList<Call>()
    @Volatile private var refuse: (Call) -> Int? = { null }
    private lateinit var server: HttpServer
    private val realBase = Stripe.getApiBase()

    @BeforeEach
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/checkout/sessions") { ex ->
            val form = ex.requestBody.readBytes().decodeToString().split("&").filter { "=" in it }
                .associate { p -> p.split("=", limit = 2).map { URLDecoder.decode(it, "UTF-8") }.let { it[0] to it[1] } }
            val call = Call(ex.requestHeaders.getFirst("Stripe-Version"), ex.requestHeaders.getFirst("Idempotency-Key"), form)
            calls += call
            val error = refuse(call)
            val body = if (error == null) """{"id":"cs_${calls.size}_${call.key}","object":"checkout.session","url":"https://pay.test/${calls.size}"}"""
            else """{"error":{"type":"${if (error == 400) "invalid_request_error" else "api_error"}","message":"recusado","param":"branding_settings"}}"""
            ex.sendResponseHeaders(error ?: 200, body.toByteArray().size.toLong())
            ex.responseBody.use { it.write(body.toByteArray()) }
        }
        server.start()
        Stripe.overrideApiBase("http://127.0.0.1:${server.address.port}")
    }

    @AfterEach
    fun stop() {
        Stripe.overrideApiBase(realBase)
        server.stop(0)
    }

    private fun row(user: UUID) = jdbc.sql("SELECT status, stripe_session_id FROM payments WHERE user_id = :u").param("u", user)
        .query { rs, _ -> rs.getString(1) to rs.getString(2) }.single()

    @Test
    fun `payment page shows the app name and keeps the price and the origin mark`() {
        val u = newUser()
        assertEquals("https://pay.test/1", payments.createCheckout(u, "STARTER", true))
        val c = calls.single()
        assertEquals(props.brandName, c.brand)
        assertEquals(BRANDING_API_VERSION, c.version)
        assertEquals("499", c.form["line_items[0][price_data][unit_amount]"])
        assertEquals("motionme", c.form["metadata[app]"])
        assertEquals("motionme", c.form["payment_intent_data[metadata][app]"])
        assertEquals("CREATED", row(u).first)
    }

    @Test
    fun `if Stripe refuses the name the purchase goes on without it`() {
        refuse = { if (it.brand != null) 400 else null }
        val u = newUser()
        assertEquals("https://pay.test/2", payments.createCheckout(u, "STARTER", true))
        assertEquals(2, calls.size)
        val (first, second) = calls
        assertEquals(first.form.filterKeys { !it.startsWith("branding_settings") }, second.form, "so o nome pode mudar entre tentativas")
        assertEquals(Stripe.API_VERSION, second.version, "a segunda tentativa e o pedido de sempre")
        assertNotEquals(first.key, second.key)
        val (status, session) = row(u)
        assertEquals("CREATED", status)
        assertTrue(session!!.startsWith("cs_2_"), "guarda a sessao que ficou aberta")
    }

    @Test
    fun `a real refusal or an outage still fails the payment`() {
        refuse = { 400 }
        val bad = newUser()
        assertThrows<ExternalServiceException> { payments.createCheckout(bad, "STARTER", true) }
        assertEquals("FAILED", row(bad).first)

        calls.clear()
        refuse = { 500 }
        val down = newUser()
        assertThrows<ExternalServiceException> { payments.createCheckout(down, "STARTER", true) }
        assertEquals("FAILED", row(down).first)
        assertFalse(calls.any { it.brand == null }, "avaria do Stripe nao e recusa do nome: nao abre uma segunda sessao")
    }
}
