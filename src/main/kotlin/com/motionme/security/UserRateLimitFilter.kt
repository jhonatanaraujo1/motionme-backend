package com.motionme.security

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.OncePerRequestFilter
import java.util.UUID

/**
 * Limite por USUARIO (nao por IP) nas rotas que gastam dinheiro ou recurso: criar checkout (linha no banco +
 * sessao Stripe), upload (storage) e geracao (custo de provedor). Roda depois do JwtAuthFilter. Contadores no
 * Postgres (todas as replicas); banco indisponivel => 503 (fail-closed), nunca gasto sem limite.
 */
class UserRateLimitFilter(private val store: RateLimitStore) : OncePerRequestFilter() {
    private data class Rule(val prefix: String, val perMinute: Int)

    private val log = LoggerFactory.getLogger(javaClass)
    private val rules = listOf(
        Rule("/api/v1/payments/checkout", 5),
        Rule("/api/v1/assets", 10),
        Rule("/api/v1/generations", 10),
    )

    override fun shouldNotFilter(request: HttpServletRequest) =
        request.method != "POST" || rules.none { request.requestURI.startsWith(it.prefix) }

    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val user = SecurityContextHolder.getContext().authentication?.principal as? UUID
        if (user == null) {
            chain.doFilter(request, response)
            return
        }
        val rule = rules.first { request.requestURI.startsWith(it.prefix) }
        val hits = try {
            store.hit("user:${rule.prefix}:$user", 60)
        } catch (e: Exception) {
            log.error("event=rate_limit_store_unavailable scope=user", e)
            response.unavailable()
            return
        }
        if (hits <= rule.perMinute) chain.doFilter(request, response) else response.tooMany(60)
    }
}
