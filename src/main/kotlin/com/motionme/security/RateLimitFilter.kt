package com.motionme.security

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.web.filter.OncePerRequestFilter

/** Resposta 429/503 padrao dos limitadores. 503 = nao deu para contar (banco indisponivel): falha FECHADA. */
internal fun HttpServletResponse.tooMany(retryAfter: Long) {
    status = 429
    setHeader("Retry-After", retryAfter.toString())
}

internal fun HttpServletResponse.unavailable() {
    status = 503
    setHeader("Retry-After", "5")
}

/**
 * Limita tentativas nas rotas de auth (prefixo /api/v1/auth/) por IP (anti brute-force). Contadores no Postgres:
 * valem para todas as replicas. Se o banco falhar, responde 503 (fail-closed) em vez de abrir a rota.
 */
class RateLimitFilter(private val store: RateLimitStore, private val clientIp: ClientIp = ClientIp(""), private val perMinute: Int = 10) : OncePerRequestFilter() {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun shouldNotFilter(request: HttpServletRequest) = !request.requestURI.startsWith("/api/v1/auth/")

    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val hits = try {
            store.hit("ip:auth:${clientIp.of(request)}", 60)
        } catch (e: Exception) {
            log.error("event=rate_limit_store_unavailable scope=ip", e)
            response.unavailable()
            return
        }
        if (hits <= perMinute) chain.doFilter(request, response) else response.tooMany(60)
    }
}
