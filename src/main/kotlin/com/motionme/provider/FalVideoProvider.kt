package com.motionme.provider

import com.motionme.config.AppProperties
import com.motionme.domain.JobType
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientResponseException
import java.net.http.HttpClient
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Adapter fal.ai (VIDEO_PROVIDER=fal): Kling Motion Control pela fila (queue.fal.run).
 * Cada submit GASTA dinheiro real (preco por segundo de saida). Por isso:
 *  - exige FAL_KEY (nunca em codigo/git) e falha no arranque se faltar;
 *  - teto duro de submissoes por hora (FAL_MAX_SUBMITS_PER_HOUR) para limitar o gasto de uma falha/abuso;
 *  - so cobra o que o fal cobrar: o GenerationService continua a debitar moedas ANTES e a estornar se submit() lancar.
 * NAO VERIFICADO contra a API real (sem chave ate agora): confirmar no teste de fumo com saldo pequeno.
 */
@Component
@ConditionalOnProperty(prefix = "app", name = ["video-provider"], havingValue = "fal")
class FalVideoProvider(props: AppProperties) : VideoProvider {
    override val name = "fal"
    private val log = LoggerFactory.getLogger(javaClass)
    private val cfg = props.fal
    private val model = cfg.model.trim('/')
    private val swapModel = cfg.swapModel.trim('/')
    private val standardModel = cfg.standardModel.trim('/')
    /** A fila usa so os 2 primeiros segmentos do modelo (ex.: fal-ai/kling-video) nas rotas /requests/{id}. */
    private fun base(m: String) = m.split('/').take(2).joinToString("/")
    /** O id guardado no job leva o prefixo do modo para o poll saber a que modelo perguntar (ids antigos sem prefixo = Kling). */
    private fun routeOf(providerJobId: String): Pair<String, String> =
        if (providerJobId.startsWith(SWAP_PREFIX)) base(swapModel) to providerJobId.removePrefix(SWAP_PREFIX) else base(model) to providerJobId

    private val client: RestClient

    private val windowStart = AtomicLong(0)
    private val windowCount = AtomicInteger(0)

    init {
        require(cfg.apiKey.isNotBlank()) { "FAL_KEY is required when VIDEO_PROVIDER=fal" }
        require(cfg.maxSubmitsPerHour > 0) { "FAL_MAX_SUBMITS_PER_HOUR must be > 0" }
        val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
        val factory = JdkClientHttpRequestFactory(http).apply { setReadTimeout(Duration.ofSeconds(30)) }
        client = RestClient.builder()
            .baseUrl("https://queue.fal.run")
            .requestFactory(factory)
            .defaultHeader("Authorization", "Key ${cfg.apiKey}")
            .build()
    }

    override fun submit(request: ProviderRequest): String {
        checkBudget()
        if (request.jobType == JobType.PERSON_SWAP) return submitSwap(request)
        val body = linkedMapOf<String, Any>(
            "image_url" to request.photoUrl,
            "video_url" to request.referenceVideoUrl,
            // 'video': a orientacao segue o video de referencia (melhor para danca, ate 30 s).
            "character_orientation" to "video",
            "keep_original_sound" to false,
            "enable_safety_checker" to true,
        )
        request.sceneryPrompt?.takeIf { it.isNotBlank() }?.let { body["prompt"] = it }
        val resp = try {
            client.post().uri("/${if (request.jobType == JobType.MOTION_TRANSFER_STD) standardModel else model}").contentType(MediaType.APPLICATION_JSON).body(body)
                .retrieve().body(Map::class.java)
        } catch (e: RestClientResponseException) {
            log.error("fal submit rejected for job {}: HTTP {}", request.jobId, e.statusCode.value())
            throw IllegalStateException("fal rejected the request (HTTP ${e.statusCode.value()})")
        }
        val id = resp?.get("request_id") as? String ?: throw IllegalStateException("fal returned no request_id")
        require(id.length <= 100 && id.all { it.isLetterOrDigit() || it == '-' }) { "unexpected fal request_id" }
        log.info("event=fal_submit job={} request={}", request.jobId, id)
        return id
    }

    /** "No video do trend": PixVerse Swap em modo person (mantem cenario e coreografia do video; troca a pessoa pela da foto). */
    private fun submitSwap(request: ProviderRequest): String {
        val body = linkedMapOf<String, Any>(
            "image_url" to request.photoUrl,
            "video_url" to request.referenceVideoUrl,
            "mode" to "person",
            "resolution" to "720p",
            "original_sound_switch" to false,
            "enable_safety_checker" to true,
        )
        val resp = try {
            client.post().uri("/$swapModel").contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(Map::class.java)
        } catch (e: RestClientResponseException) {
            log.error("fal swap submit rejected for job {}: HTTP {}", request.jobId, e.statusCode.value())
            throw IllegalStateException("fal rejected the swap request (HTTP ${e.statusCode.value()})")
        }
        val id = resp?.get("request_id") as? String ?: throw IllegalStateException("fal returned no request_id")
        require(id.length <= 100 && id.all { it.isLetterOrDigit() || it == '-' }) { "unexpected fal request_id" }
        log.info("event=fal_submit_swap job={} request={}", request.jobId, id)
        return SWAP_PREFIX + id
    }

    override fun poll(providerJobId: String): ProviderStatus {
        val (requestBase, id) = routeOf(providerJobId)
        val status = try {
            client.get().uri("/$requestBase/requests/$id/status").retrieve().body(Map::class.java)
        } catch (e: RestClientResponseException) {
            return if (isPermanent(e.statusCode)) ProviderStatus.Failed("provider_error_${e.statusCode.value()}")
            else throw e // transitorio: o worker repete no proximo ciclo
        }
        return when (status?.get("status")) {
            "IN_QUEUE", "IN_PROGRESS" -> ProviderStatus.Processing
            "COMPLETED" -> fetchResult(requestBase, id)
            else -> ProviderStatus.Failed("provider_unknown_status")
        }
    }

    private fun fetchResult(requestBase: String, id: String): ProviderStatus {
        val result = try {
            client.get().uri("/$requestBase/requests/$id").retrieve().body(Map::class.java)
        } catch (e: RestClientResponseException) {
            // 422/4xx no resultado = geracao recusada (ex.: filtro de seguranca): estorno.
            return if (isPermanent(e.statusCode)) ProviderStatus.Failed("provider_rejected_${e.statusCode.value()}") else throw e
        }
        val url = ((result?.get("video") as? Map<*, *>)?.get("url")) as? String
        // So aceitamos HTTPS do CDN do fal: o URL acaba no <video src> do utilizador.
        if (url == null || !url.startsWith("https://") || !isFalHost(url)) return ProviderStatus.Failed("provider_no_video")
        return ProviderStatus.Succeeded(url)
    }

    private fun isFalHost(url: String): Boolean {
        val host = runCatching { java.net.URI(url).host?.lowercase() }.getOrNull() ?: return false
        return host == "fal.media" || host.endsWith(".fal.media") || host == "fal.run" || host.endsWith(".fal.run")
    }

    private fun isPermanent(code: HttpStatusCode) = code.is4xxClientError && code.value() != 429 && code.value() != 408

    private companion object {
        const val SWAP_PREFIX = "swap:"
    }

    /** Teto duro de gasto: no maximo N submissoes por hora neste processo. */
    @Synchronized
    private fun checkBudget() {
        val now = Instant.now().epochSecond
        if (now - windowStart.get() >= 3600) {
            windowStart.set(now)
            windowCount.set(0)
        }
        if (windowCount.incrementAndGet() > cfg.maxSubmitsPerHour) {
            windowCount.decrementAndGet()
            log.error("event=fal_budget_cap_hit cap={} - REVISAO HUMANA se for inesperado", cfg.maxSubmitsPerHour)
            throw IllegalStateException("provider hourly budget cap reached")
        }
    }
}
