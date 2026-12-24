package com.motionme.security

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.OncePerRequestFilter
import java.security.MessageDigest

/**
 * Porta do Ops (/api/v1/ops): so entra quem traz OPS_API_SECRET. E uma chave de servidor para servidor (o Ops Console
 * valida primeiro a sessao do administrador), nunca do browser. Sem segredo configurado, ou curto, a porta fica fechada.
 * Uma conta de cliente nunca aqui chega: o papel OPS so nasce deste filtro.
 */
class OpsAuthFilter(secret: String) : OncePerRequestFilter() {
    private val out = LoggerFactory.getLogger(OpsAuthFilter::class.java)
    private val expected: ByteArray? = secret.trim().takeIf { it.length >= MIN_LENGTH }?.let(::digest)

    init {
        if (secret.isNotBlank() && expected == null) out.error("event=ops_secret_too_short OPS_API_SECRET needs at least $MIN_LENGTH characters: /api/v1/ops stays closed")
    }

    override fun shouldNotFilter(request: HttpServletRequest) = !request.requestURI.startsWith(PATH)

    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val given = request.getHeader(HEADER)
        val context = SecurityContextHolder.getContext()
        context.authentication = null // um JWT de cliente nao conta para nada nesta porta
        // Compara resumos do mesmo tamanho: o tempo de resposta nao revela quanto do segredo esta certo.
        if (expected != null && given != null && MessageDigest.isEqual(digest(given.trim()), expected)) {
            val actor = request.getHeader(ACTOR_HEADER)?.take(160)?.ifBlank { null } ?: "ops"
            context.authentication = UsernamePasswordAuthenticationToken(actor, null, listOf(SimpleGrantedAuthority("ROLE_OPS")))
        }
        chain.doFilter(request, response)
    }

    companion object {
        const val PATH = "/api/v1/ops"
        const val HEADER = "X-Ops-Key"
        const val ACTOR_HEADER = "X-Ops-Actor"
        const val MIN_LENGTH = 32

        private fun digest(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
    }
}
