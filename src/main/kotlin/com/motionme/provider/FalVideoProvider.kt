package com.motionme.provider

import com.motionme.config.AppProperties
import com.motionme.domain.JobType
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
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
class FalVideoProvider(props: AppProperties, private val magicHour: ObjectProvider<MagicHourClient>) : VideoProvider {
    override val name = "fal"
    private val log = LoggerFactory.getLogger(javaClass)
    private val cfg = props.fal
    private val engine = props.personPick.engine
    /**
     * Os pedidos CHARACTER_REPLACE vao para o motor escolhido em PERSON_PICK_ENGINE: FAL (H3 Max Recast, defeito; id `rc:`),
     * MAGICHOUR (so se houver chave; id `mh:`) ou OFF. O `provider` gravado no job continua "fal" (para o worker o consultar).
     * Todos passam pelo teto por hora. Ter motor NAO liga a funcionalidade: falta o preco ativo (PersonPickGate).
     */
    override val supportsPersonPick: Boolean
        get() = when (engine) {
            AppProperties.PersonPick.Engine.FAL -> true
            AppProperties.PersonPick.Engine.MAGICHOUR -> magicHour.ifAvailable != null
            AppProperties.PersonPick.Engine.OFF -> false
        }
    /** O H3 Max aceita ate 4 fotos de referencia (uma por pessoa nova); a Magic Hour troca uma de cada vez. */
    override val maxPersonReplacements: Int
        get() = if (engine == AppProperties.PersonPick.Engine.FAL) RECAST_MAX_PEOPLE else 1
    private val model = cfg.model.trim('/')
    private val swapModel = cfg.swapModel.trim('/')
    private val standardModel = cfg.standardModel.trim('/')
    private val recastModel = cfg.recastModel.trim('/')
    /** A fila usa so os 2 primeiros segmentos do modelo (ex.: fal-ai/kling-video) nas rotas /requests/{id}. */
    private fun base(m: String) = m.split('/').take(2).joinToString("/")
    /** O id guardado no job leva o prefixo do modo para o poll saber a que modelo perguntar (ids antigos sem prefixo = Kling). */
    private fun routeOf(providerJobId: String): Pair<String, String> =
        when {
            providerJobId.startsWith(SWAP_PREFIX) -> base(swapModel) to providerJobId.removePrefix(SWAP_PREFIX)
            providerJobId.startsWith(RECAST_PREFIX) -> base(recastModel) to providerJobId.removePrefix(RECAST_PREFIX)
            else -> base(model) to providerJobId
        }

    private val client: RestClient

    private val windowStart = AtomicLong(0)
    private val windowCount = AtomicInteger(0)

    init {
        require(cfg.apiKey.isNotBlank()) { "FAL_KEY is required when VIDEO_PROVIDER=fal" }
        require(cfg.maxSubmitsPerHour > 0) { "FAL_MAX_SUBMITS_PER_HOUR must be > 0" }
        require(cfg.recastResolution in RECAST_RESOLUTIONS) { "FAL_RECAST_RESOLUTION must be one of $RECAST_RESOLUTIONS" }
        require(cfg.baseUrl.startsWith("https://") || cfg.baseUrl.startsWith("http://127.0.0.1:")) { "app.fal.base-url must be https (or 127.0.0.1 in tests)" }
        val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
        val factory = JdkClientHttpRequestFactory(http).apply { setReadTimeout(Duration.ofSeconds(30)) }
        client = RestClient.builder()
            .baseUrl(cfg.baseUrl)
            .requestFactory(factory)
            .defaultHeader("Authorization", "Key ${cfg.apiKey}")
            .build()
    }

    override fun submit(request: ProviderRequest): String {
        // Pedido invalido (duracao fora de 5-30 s) falha ANTES de consumir uma vaga do teto por hora: nao gasta nada.
        if (request.jobType == JobType.CHARACTER_REPLACE && engine == AppProperties.PersonPick.Engine.FAL) requireRecastDuration(request)
        checkBudget()
        if (request.jobType == JobType.CHARACTER_REPLACE) {
            return when (engine) {
                AppProperties.PersonPick.Engine.FAL -> submitRecast(request)
                AppProperties.PersonPick.Engine.MAGICHOUR -> {
                    check(request.people().size <= 1) { "Magic Hour replaces one person at a time" }
                    val mh = magicHour.ifAvailable ?: throw IllegalStateException("person pick is not available (no MAGICHOUR_API_KEY)")
                    MAGICHOUR_PREFIX + mh.submit(request)
                }
                AppProperties.PersonPick.Engine.OFF -> throw IllegalStateException("person pick is switched off (PERSON_PICK_ENGINE=OFF)")
            }
        }
        if (request.jobType == JobType.PERSON_SWAP) return submitSwap(request)
        val body = FalRequestBodies.motionTransfer(request)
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
        val body = FalRequestBodies.swap(request)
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

    /** "Escolha da pessoa": H3 Max Recast (uma foto, o som do video original fica sempre). O endpoint pede 5 a 30 s. */
    private fun submitRecast(request: ProviderRequest): String {
        val seconds = requireRecastDuration(request)
        val count = request.people().size.coerceAtLeast(1)
        val body = FalRequestBodies.recast(request, cfg.recastResolution)
        val resp = try {
            client.post().uri("/$recastModel").contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(Map::class.java)
        } catch (e: RestClientResponseException) {
            log.error("fal recast submit rejected for job {}: HTTP {}", request.jobId, e.statusCode.value())
            throw IllegalStateException("fal rejected the recast request (HTTP ${e.statusCode.value()})")
        }
        val id = resp?.get("request_id") as? String ?: throw IllegalStateException("fal returned no request_id")
        require(id.length <= 100 && id.all { it.isLetterOrDigit() || it == '-' }) { "unexpected fal request_id" }
        log.info("event=fal_submit_recast job={} request={} resolution={} seconds={} people={}", request.jobId, id, cfg.recastResolution, seconds, count)
        return RECAST_PREFIX + id
    }

    private fun requireRecastDuration(request: ProviderRequest): Int {
        val seconds = request.durationSeconds
        check(seconds != null && seconds in RECAST_MIN_SECONDS..RECAST_MAX_SECONDS) { "recast needs a $RECAST_MIN_SECONDS-$RECAST_MAX_SECONDS s video (got $seconds)" }
        val count = request.people().size
        check(count in 1..RECAST_MAX_PEOPLE) { "recast takes 1-$RECAST_MAX_PEOPLE people (got $count)" }
        return seconds
    }

    override fun poll(providerJobId: String): ProviderStatus {
        if (providerJobId.startsWith(MAGICHOUR_PREFIX)) {
            // Chave removida depois de submeter: nao ha como perguntar. Falha ja (estorna) em vez de esperar o timeout.
            val mh = magicHour.ifAvailable ?: return ProviderStatus.Failed("provider_unavailable")
            return mh.poll(providerJobId.removePrefix(MAGICHOUR_PREFIX))
        }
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
        const val RECAST_PREFIX = "rc:"
        const val MAGICHOUR_PREFIX = "mh:"
        const val RECAST_MIN_SECONDS = 5
        const val RECAST_MAX_SECONDS = 30
        const val RECAST_MAX_PEOPLE = 4
        val RECAST_RESOLUTIONS = setOf("768P", "1080P")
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
