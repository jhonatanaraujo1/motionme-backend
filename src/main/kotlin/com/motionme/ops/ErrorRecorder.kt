package com.motionme.ops

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.AppenderBase
import com.motionme.service.OpsAlerts
import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes
import java.security.MessageDigest
import java.util.concurrent.ArrayBlockingQueue

/**
 * Tudo o que a app regista como ERROR (pedidos que rebentam E tarefas de fundo: worker, emails, pagamentos) fica guardado
 * e agrupado para o Ops. Escuta o log em vez de espalhar chamadas pelo codigo: um erro novo aparece sem ninguem se lembrar.
 * A mensagem e limpa de emails, chaves e links assinados antes de sair da memoria.
 */
@Component
class ErrorRecorder(private val jdbc: JdbcTemplate) {
    private data class Captured(val fingerprint: String, val source: String, val exception: String?, val message: String, val location: String?, val route: String?)

    private val log = LoggerFactory.getLogger(javaClass)
    private val queue = ArrayBlockingQueue<Captured>(2_000)

    private val appender = object : AppenderBase<ILoggingEvent>() {
        override fun append(e: ILoggingEvent) {
            if (e.level != Level.ERROR || e.loggerName in IGNORED) return
            queue.offer(capture(e))
        }
    }

    @PostConstruct
    fun attach() {
        val context = LoggerFactory.getILoggerFactory() as? LoggerContext ?: return
        appender.context = context
        appender.name = "ops-errors"
        appender.start()
        context.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(appender)
    }

    @PreDestroy
    fun detach() {
        (LoggerFactory.getILoggerFactory() as? LoggerContext)?.getLogger(Logger.ROOT_LOGGER_NAME)?.detachAppender(appender)
        appender.stop()
        flush()
    }

    private fun capture(e: ILoggingEvent): Captured {
        val thrown = e.throwableProxy
        val source = e.loggerName.substringAfterLast('.').take(160)
        val exception = thrown?.className?.substringAfterLast('.')?.take(160)
        val location = thrown?.stackTraceElementProxyArray?.map { it.stackTraceElement }
            ?.firstOrNull { it.className.startsWith("com.motionme.") }?.let { "${it.fileName}:${it.lineNumber}" }?.take(200)
        val detail = listOfNotNull(e.formattedMessage, thrown?.message).joinToString(": ")
        val route = (RequestContextHolder.getRequestAttributes() as? ServletRequestAttributes)?.request
            ?.let { "${it.method} ${RequestLogFilter.routeOf(it)}" }?.take(220)
        // O MODELO da mensagem ("job {} falhou"), e nao o texto final: ids diferentes contam como o mesmo erro.
        val identity = listOf(source, exception, location, e.message).joinToString("|")
        return Captured(sha256(identity), source, exception, Scrub.text(detail, 500), location, route)
    }

    @Scheduled(fixedDelay = 5_000, initialDelay = 5_000)
    fun flush() {
        val batch = ArrayList<Captured>()
        if (queue.drainTo(batch) == 0) return
        try {
            batch.groupBy { it.fingerprint }.forEach { (fingerprint, same) ->
                val c = same.last()
                jdbc.update(
                    """INSERT INTO app_errors (fingerprint, source, exception, message, location, route, hits) VALUES (?, ?, ?, ?, ?, ?, ?)
                       ON CONFLICT (fingerprint) DO UPDATE SET hits = app_errors.hits + EXCLUDED.hits, message = EXCLUDED.message,
                         route = coalesce(EXCLUDED.route, app_errors.route), last_seen = now()""",
                    fingerprint, c.source, c.exception, c.message, c.location, c.route, same.size,
                )
                jdbc.update(
                    """INSERT INTO app_error_days (fingerprint, day, hits) VALUES (?, (now() AT TIME ZONE 'Europe/Lisbon')::date, ?)
                       ON CONFLICT (fingerprint, day) DO UPDATE SET hits = app_error_days.hits + EXCLUDED.hits""",
                    fingerprint, same.size,
                )
            }
        } catch (e: Exception) {
            log.warn("event=error_log_flush_failed lost={} reason={}", batch.size, e.javaClass.simpleName)
        }
    }

    @Scheduled(fixedDelay = 24 * 3_600_000L, initialDelay = 900_000)
    fun purge() {
        try {
            jdbc.update("DELETE FROM app_errors WHERE last_seen < now() - interval '90 days'")
        } catch (e: Exception) {
            log.warn("event=error_log_purge_failed reason={}", e.javaClass.simpleName)
        }
    }

    companion object {
        /** Os alertas tem historico proprio; o proprio gravador nunca se regista a si mesmo. */
        private val IGNORED = setOf(OpsAlerts::class.java.name, ErrorRecorder::class.java.name)

        private fun sha256(s: String): String =
            MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
