package com.motionme

import com.motionme.config.AppProperties
import com.motionme.domain.AssetKind
import com.motionme.domain.JobType
import com.motionme.service.ConsentService
import com.motionme.service.CreateJob
import com.motionme.service.GenerationService
import com.motionme.service.LedgerService
import com.motionme.service.PaymentService
import com.motionme.service.PriceLine
import com.motionme.service.PricingService
import com.stripe.Stripe
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** ADR-057: quem so quer 1 video paga 1 video (1,99 / 3,00 / 4,99 / 5,99 EUR), do botao de pagar ate ao video na fila. */
@AutoConfigureMockMvc
class SingleVideoPurchaseTest : IntegrationTestBase() {
    @Autowired lateinit var mvc: MockMvc
    @Autowired lateinit var payments: PaymentService
    @Autowired lateinit var pricing: PricingService
    @Autowired lateinit var generation: GenerationService
    @Autowired lateinit var ledger: LedgerService
    @Autowired lateinit var consent: ConsentService
    @Autowired lateinit var props: AppProperties

    private val forms = CopyOnWriteArrayList<Map<String, String>>()
    private lateinit var server: HttpServer
    private val realBase = Stripe.getApiBase()

    @BeforeEach
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/checkout/sessions") { ex ->
            forms += ex.requestBody.readBytes().decodeToString().split("&").filter { "=" in it }
                .associate { p -> p.split("=", limit = 2).map { URLDecoder.decode(it, "UTF-8") }.let { it[0] to it[1] } }
            val body = """{"id":"cs_${UUID.randomUUID()}","object":"checkout.session","url":"https://pay.test/1"}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.start()
        Stripe.overrideApiBase("http://127.0.0.1:${server.address.port}")
    }

    @AfterEach
    fun stop() {
        Stripe.overrideApiBase(realBase)
        server.stop(0)
    }

    private fun payAndConfirm(user: UUID, code: String): Int {
        payments.createCheckout(user, code, true)
        val cents = forms.last().getValue("line_items[0][price_data][unit_amount]").toInt()
        val (id, session) = jdbc.sql("SELECT id, stripe_session_id FROM payments WHERE user_id = :u").param("u", user)
            .query { rs, _ -> rs.getObject(1, UUID::class.java) to rs.getString(2) }.single()
        val payload = """{"id":"evt_${UUID.randomUUID()}","object":"event","type":"checkout.session.completed","data":{"object":{
            "id":"$session","object":"checkout.session","client_reference_id":"$id","amount_total":$cents,"currency":"eur","payment_status":"paid"}}}"""
        val t = System.currentTimeMillis() / 1000
        val sig = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec("whsec_test_only".toByteArray(), "HmacSHA256")) }
            .doFinal("$t.$payload".toByteArray()).joinToString("") { "%02x".format(it) }
        mvc.perform(post("/api/v1/webhooks/stripe").contentType(MediaType.APPLICATION_JSON).content(payload).header("Stripe-Signature", "t=$t,v1=$sig"))
            .andExpect(status().isOk)
        return cents
    }

    @Test
    fun `each single purchase costs what the founder decided and gives exactly one video`() {
        val coinsOf = allLines().associate { it.jobType to it.coins }
        val packs = payments.packages().associateBy { it.code }
        for ((code, line, cents) in listOf(
            Triple("NORMAL_1", "MOTION_TRANSFER_STD", 199),
            Triple("FOTO_1", "MOTION_TRANSFER", 300),
            Triple("STARTER", "CHARACTER_REPLACE", 499),
            Triple("TREND_LONGO_1", "CHARACTER_REPLACE_LONG", 599),
        )) {
            assertEquals(cents, packs.getValue(code).priceCents, code)
            assertEquals(coinsOf.getValue(line), packs.getValue(code).coins, "$code tem de dar exatamente 1 video, sem sobrar nem faltar")
            val u = newUser()
            assertEquals(cents, payAndConfirm(u, code), "$code: valor pedido ao Stripe")
            assertEquals(coinsOf.getValue(line).toLong(), ledger.balance(u), "$code: moedas creditadas")
        }
    }

    @Test
    fun `each photo price pays for one video in the customer's own photo, from checkout to queue`() {
        for ((code, type, price) in listOf(Triple("NORMAL_1", JobType.MOTION_TRANSFER_STD, 199 to 40), Triple("FOTO_1", JobType.MOTION_TRANSFER, 300 to 65))) {
            val u = newUser()
            assertEquals(price.first, payAndConfirm(u, code))
            consent.accept(u, consent.currentVersion, "127.0.0.1")
            val job = generation.create(u, CreateJob(type, asset(u, AssetKind.PHOTO), asset(u, AssetKind.REFERENCE_VIDEO), null, null, null))
            assertEquals(price.second, job.coinsCharged, code)
            assertEquals(0, ledger.balance(u), code)
        }
    }

    @Test
    fun `the combos stay and are always cheaper per coin than buying one by one`() {
        val packs = payments.packages()
        val perCoin = packs.associate { it.code to it.priceCents.toDouble() / it.coins }
        val singles = listOf("NORMAL_1", "FOTO_1", "STARTER", "TREND_LONGO_1").map(perCoin::getValue)
        for (combo in listOf("PRO", "MAX")) assertTrue(singles.all { it > perCoin.getValue(combo) }, "$combo tem de compensar: $perCoin")
    }

    @Test
    fun `every price keeps the minimum margin with the new packs`() {
        val p = props.pricing
        val net = pricing.worstNetCentsPerCoin(p.vatRate, p.gatewayFeePct, p.gatewayFeeFixedCents)
        for (l in allLines()) assertTrue(l.coins * net >= l.estProviderCostCents * p.minMargin, "${l.jobType}: a app nao arrancava")
    }

    /** Todas as linhas, ligadas ou nao: outros testes desligam precos na base partilhada. */
    private fun allLines(): List<PriceLine> = jdbc.sql("SELECT job_type, coins, est_provider_cost_cents FROM job_prices")
        .query { rs, _ -> PriceLine(rs.getString(1), rs.getInt(2), rs.getInt(3)) }.list()

    private fun asset(user: UUID, kind: AssetKind): UUID {
        val id = UUID.randomUUID()
        jdbc.sql("INSERT INTO assets (id, user_id, kind, storage_key, content_type, size_bytes, sha256) VALUES (:id, :u, :k, :key, 'image/png', 10, :h)")
            .param("id", id).param("u", user).param("k", kind.name).param("key", "users/$user/$id.bin").param("h", "0".repeat(64)).update()
        return id
    }
}
