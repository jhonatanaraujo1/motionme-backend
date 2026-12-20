package com.motionme.provider

import com.motionme.config.AppProperties
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientResponseException
import java.net.URI
import java.net.http.HttpClient
import java.time.Duration

/** Corpo do pedido, separado do cliente HTTP para se testar SEM rede, sem chave e sem gastar creditos. */
internal object MagicHourRequestBodies {
    /** minimax-h3 no modo "replace": 1 a 30 s. A pessoa e escolhida por UM ponto (pixeis do video original + segundo). */
    fun characterReplace(request: ProviderRequest, model: String, resolution: String): Map<String, Any> {
        val target = requireNotNull(request.target) { "CHARACTER_REPLACE needs a target person" }
        val end = (request.durationSeconds ?: 10).coerceIn(1, 30)
        // Segundo do ponto: tem de estar dentro do clip [0, end). Nunca enviar um ponto fora do que se pede.
        val at = target.seconds.coerceIn(0.0, end - 0.1)
        return linkedMapOf(
            "name" to "motionme-${request.jobId}",
            "model" to model,
            "resolution" to resolution,
            "start_seconds" to 0,
            "end_seconds" to end,
            "assets" to linkedMapOf("video_file_path" to request.referenceVideoUrl, "image_file_path" to request.photoUrl),
            "style" to linkedMapOf(
                "mode" to "replace",
                "selection_mode" to "point",
                "points" to listOf(linkedMapOf("position_x" to target.x, "position_y" to target.y, "time_seconds" to at)),
            ),
        )
    }
}

/**
 * Cliente da Magic Hour (Character Replace). So existe com MAGICHOUR_API_KEY. Cada pedido GASTA creditos pagos:
 * o teto de pedidos por hora e o do `FalVideoProvider` (que delega aqui), e o GenerationService debita as moedas antes
 * e estorna se `submit` lancar. A chave nunca e registada em log.
 * NAO VERIFICADO contra a API real: escrito a partir da documentacao publica (docs.magichour.ai, 20/12/2026).
 */
@Component
@ConditionalOnExpression("!'\${app.magic-hour.api-key:}'.isBlank()")
class MagicHourClient(props: AppProperties) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val cfg = props.magicHour
    private val client: RestClient

    init {
        require(cfg.apiKey.isNotBlank()) { "MAGICHOUR_API_KEY is required" }
        // A chave so vai para o endereco oficial (ou para um servidor local nos testes): nunca para um host arbitrario.
        require(cfg.baseUrl.startsWith("https://") || cfg.baseUrl.startsWith("http://127.0.0.1") || cfg.baseUrl.startsWith("http://localhost")) {
            "app.magic-hour.base-url must be https"
        }
        val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
        val factory = JdkClientHttpRequestFactory(http).apply { setReadTimeout(Duration.ofSeconds(60)) }
        client = RestClient.builder().baseUrl(cfg.baseUrl.trimEnd('/')).requestFactory(factory)
            .defaultHeader("Authorization", "Bearer ${cfg.apiKey}").build()
    }

    /** Devolve o id do projeto de video. A `Idempotency-Key` e o id do job: repetir o pedido nunca cobra duas vezes. */
    fun submit(request: ProviderRequest): String {
        val body = MagicHourRequestBodies.characterReplace(request, cfg.model, cfg.resolution)
        val resp = try {
            client.post().uri("/v1/character-replace").contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", request.jobId.toString()).body(body).retrieve().body(Map::class.java)
        } catch (e: RestClientResponseException) {
            // 402 = sem creditos na conta Magic Hour: e um problema NOSSO (alerta), nao do cliente. O job e estornado.
            log.error("event=magichour_submit_rejected job={} http={}", request.jobId, e.statusCode.value())
            throw IllegalStateException("magichour rejected the request (HTTP ${e.statusCode.value()})")
        }
        val id = resp?.get("id") as? String ?: throw IllegalStateException("magichour returned no id")
        require(id.length <= 100 && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }) { "unexpected magichour id" }
        // Custo REAL em creditos: e daqui que sai o preco certo em moedas (ver V33). Estimativa ate o video acabar.
        log.info("event=magichour_submit job={} project={} credits_charged={}", request.jobId, id, resp["credits_charged"])
        return id
    }

    fun poll(projectId: String): ProviderStatus {
        val project = try {
            client.get().uri("/v1/video-projects/{id}", projectId).retrieve().body(Map::class.java)
        } catch (e: RestClientResponseException) {
            return if (isPermanent(e.statusCode.value())) ProviderStatus.Failed("provider_error_${e.statusCode.value()}") else throw e
        }
        return when (project?.get("status")) {
            "queued", "rendering", "draft" -> ProviderStatus.Processing
            "complete" -> result(projectId, project)
            "error" -> {
                val code = ((project["error"] as? Map<*, *>)?.get("code") as? String)?.take(60) ?: "unknown"
                log.warn("event=magichour_project_error project={} code={}", projectId, code)
                ProviderStatus.Failed("provider_error_$code")
            }
            "canceled" -> ProviderStatus.Failed("provider_canceled")
            else -> ProviderStatus.Failed("provider_unknown_status")
        }
    }

    private fun result(projectId: String, project: Map<*, *>): ProviderStatus {
        val url = ((project["downloads"] as? List<*>)?.firstOrNull() as? Map<*, *>)?.get("url") as? String
        if (url == null || !allowedResult(url)) {
            log.error("event=magichour_result_rejected project={} host={}", projectId, runCatching { URI(url!!).host }.getOrNull())
            return ProviderStatus.Failed("provider_no_video")
        }
        log.info("event=magichour_complete project={} credits_charged={}", projectId, project["credits_charged"])
        return ProviderStatus.Succeeded(url)
    }

    /** O URL acaba no arquivo e no <video> do cliente: so https, so os hosts da lista (anti-SSRF). */
    private fun allowedResult(url: String): Boolean {
        if (!url.startsWith("https://") || url.length > 1000) return false
        val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return false
        return cfg.resultHosts.any { host == it || host.endsWith(".$it") }
    }

    private fun isPermanent(code: Int) = code in 400..499 && code != 429 && code != 408
}
