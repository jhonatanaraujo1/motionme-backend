package com.motionme.ops

import com.motionme.config.AppProperties
import jakarta.annotation.PreDestroy
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.servlet.HandlerMapping
import java.sql.Timestamp
import java.time.Instant
import java.util.concurrent.ArrayBlockingQueue

/**
 * Trafego para o Ops. O pedido do cliente so poe uma linha numa fila em memoria (nunca espera pela base); a fila e
 * gravada em lotes de 5 em 5 segundos. Fila cheia ou base em baixo = perde-se estatistica, nunca um pedido.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
class RequestLogFilter(private val jdbc: JdbcTemplate, private val props: AppProperties) : OncePerRequestFilter() {
    private data class Hit(val method: String, val route: String, val status: Int, val ms: Int, val at: Instant)

    private val out = LoggerFactory.getLogger(RequestLogFilter::class.java)
    private val queue = ArrayBlockingQueue<Hit>(10_000)

    override fun shouldNotFilter(request: HttpServletRequest): Boolean {
        val uri = request.requestURI
        return request.method == "OPTIONS" || uri.startsWith("/actuator") || uri.startsWith("/api/v1/ops")
    }

    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val start = System.nanoTime()
        var failed = true
        try {
            chain.doFilter(request, response)
            failed = false
        } finally {
            val ms = ((System.nanoTime() - start) / 1_000_000).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
            queue.offer(Hit(request.method.take(10), routeOf(request), if (failed) 500 else response.status, ms, Instant.now()))
        }
    }

    @Scheduled(fixedDelay = 5_000, initialDelay = 5_000)
    @PreDestroy
    fun flush() {
        while (true) {
            val batch = ArrayList<Hit>(BATCH)
            if (queue.drainTo(batch, BATCH) == 0) return
            try {
                jdbc.batchUpdate(
                    "INSERT INTO request_log (method, route, status, duration_ms, created_at) VALUES (?, ?, ?, ?, ?)",
                    batch.map { arrayOf<Any>(it.method, it.route, it.status, it.ms, Timestamp.from(it.at)) },
                )
            } catch (e: Exception) {
                out.warn("event=request_log_flush_failed lost={} reason={}", batch.size, e.javaClass.simpleName)
                return
            }
        }
    }

    @Scheduled(fixedDelay = 6 * 3_600_000L, initialDelay = 600_000)
    fun purge() {
        try {
            jdbc.update("DELETE FROM request_log WHERE created_at < now() - make_interval(days => ?)", props.ops.requestLogDays.coerceIn(1, 365))
        } catch (e: Exception) {
            out.warn("event=request_log_purge_failed reason={}", e.javaClass.simpleName)
        }
    }

    companion object {
        private const val BATCH = 500
        const val NO_ROUTE = "(sem rota)"

        /** Rota-modelo (/api/v1/jobs/{id}). Sem rota (bots, 401 antes do controller) nao se guarda o URL: pode ter dados. */
        fun routeOf(request: HttpServletRequest): String =
            (request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE) as? String)?.takeIf { it != "/**" }?.take(200) ?: NO_ROUTE
    }
}
