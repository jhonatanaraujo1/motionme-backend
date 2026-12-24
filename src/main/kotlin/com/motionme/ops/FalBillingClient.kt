package com.motionme.ops

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.motionme.config.AppProperties
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant

data class FalBalance(val amount: BigDecimal, val currency: String)

data class FalCostEvent(
    val requestId: String, val endpointId: String, val occurredAt: Instant,
    val quantity: BigDecimal, val unit: String, val cost: BigDecimal,
)

/** Porque nao deu para ler. NO_PERMISSION = a chave existe mas o fal nao a deixa ver a faturacao. */
enum class FalReadError { NO_KEY, NO_PERMISSION, UNREACHABLE }

sealed interface FalRead<out T> {
    data class Ok<T>(val value: T) : FalRead<T>
    data class Failed(val error: FalReadError) : FalRead<Nothing>
}

/**
 * Leitura da faturacao do fal (saldo e custo de cada pedido). SO LE: nao gera videos, nao carrega saldo, nao gasta nada.
 * Usa a mesma FAL_KEY dos videos; se a chave nao tiver permissao de faturacao, devolve NO_PERMISSION em vez de rebentar.
 */
@Component
class FalBillingClient(props: AppProperties) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val key = props.fal.apiKey
    private val base = props.ops.falBillingUrl.trimEnd('/')
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()

    init {
        // A chave segue neste destino: so https (ou o servidor falso dos testes).
        require(base.startsWith("https://") || base.startsWith("http://127.0.0.1:")) { "app.ops.fal-billing-url must be https (or 127.0.0.1 in tests)" }
    }

    fun balance(): FalRead<FalBalance> = read("/account/billing?expand=credits") { root ->
        val credits = root.getAsJsonObject("credits")
        FalBalance(credits.get("current_balance").asBigDecimal, credits.get("currency").asString.take(3))
    }

    /** Todos os custos desde [since] (o fal aceita no maximo 90 dias por pedido). */
    fun costsSince(since: Instant): FalRead<List<FalCostEvent>> {
        val all = ArrayList<FalCostEvent>()
        var cursor: String? = null
        repeat(MAX_PAGES) {
            val query = "/models/billing-events?limit=$PAGE&start=$since" + (cursor?.let { c -> "&cursor=" + URLEncoder.encode(c, Charsets.UTF_8) } ?: "")
            when (val page = read(query) { it }) {
                is FalRead.Failed -> return page
                is FalRead.Ok -> {
                    val events = page.value.getAsJsonArray("billing_events") ?: return FalRead.Ok(all)
                    // Um registo estranho nao pode esconder os outros todos: salta-se e fica no log.
                    events.forEach { e -> parse(e.asJsonObject)?.let(all::add) }
                    cursor = page.value.get("next_cursor")?.takeIf { !it.isJsonNull }?.asString
                    val more = page.value.get("has_more")?.takeIf { !it.isJsonNull }?.asBoolean ?: false
                    if (!more || cursor == null) return FalRead.Ok(all)
                }
            }
        }
        log.warn("event=fal_costs_truncated pages={} events={}", MAX_PAGES, all.size)
        return FalRead.Ok(all)
    }

    private fun parse(o: JsonObject): FalCostEvent? = try {
        FalCostEvent(
            o.get("request_id").asString.take(120), o.get("endpoint_id").asString.take(160), Instant.parse(o.get("timestamp").asString),
            o.get("quantity").asBigDecimal, o.get("unit").asString.take(40), o.get("cost_total").asBigDecimal,
        )
    } catch (e: Exception) {
        log.warn("event=fal_cost_event_skipped reason={}", e.javaClass.simpleName)
        null
    }

    private fun <T> read(path: String, map: (JsonObject) -> T): FalRead<T> {
        if (key.isBlank()) return FalRead.Failed(FalReadError.NO_KEY)
        return try {
            val request = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(8))
                .header("Authorization", "Key $key").GET().build()
            val response = http.send(request, HttpResponse.BodyHandlers.ofString())
            when (response.statusCode()) {
                200 -> FalRead.Ok(map(JsonParser.parseString(response.body()).asJsonObject))
                401, 403 -> FalRead.Failed(FalReadError.NO_PERMISSION)
                else -> {
                    log.warn("event=fal_billing_unexpected status={}", response.statusCode())
                    FalRead.Failed(FalReadError.UNREACHABLE)
                }
            }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            FalRead.Failed(FalReadError.UNREACHABLE)
        } catch (e: Exception) {
            // So o tipo do erro: a mensagem podia trazer o pedido.
            log.warn("event=fal_billing_failed reason={}", e.javaClass.simpleName)
            FalRead.Failed(FalReadError.UNREACHABLE)
        }
    }

    private companion object {
        const val PAGE = 1000
        const val MAX_PAGES = 30
    }
}
