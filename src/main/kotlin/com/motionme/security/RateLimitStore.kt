package com.motionme.security

import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * Contadores de janela fixa no Postgres, compartilhados por todas as replicas. `hit` e UM UPSERT atomico (sem
 * ler-e-gravar), entao N requisicoes simultaneas, em qualquer replica, recebem contagens distintas e consecutivas.
 * A janela e alinhada ao relogio do BANCO (date_bin), nao ao das replicas: sem skew entre instancias.
 * Limite conhecido da janela fixa: ate 2x o limite numa virada de janela. Chamar FORA de transacao do chamador
 * (autocommit), senao um rollback desfaria a contagem de falhas.
 */
@Component
class RateLimitStore(private val jdbc: JdbcClient) {
    private val log = LoggerFactory.getLogger(javaClass)

    /** Conta mais um acerto na janela atual e devolve o total (>= 1). */
    fun hit(key: String, windowSeconds: Long): Int =
        jdbc.sql(
            """INSERT INTO rate_limits (key, window_start, hits)
               VALUES (:k, date_bin(make_interval(secs => :w), now(), TIMESTAMPTZ 'epoch'), 1)
               ON CONFLICT (key) DO UPDATE SET
                 hits = CASE WHEN rate_limits.window_start = EXCLUDED.window_start THEN rate_limits.hits + 1 ELSE 1 END,
                 window_start = EXCLUDED.window_start
               RETURNING hits""",
        ).param("k", key).param("w", windowSeconds.toDouble()).query { rs, _ -> rs.getInt(1) }.single()

    /** Acertos na janela atual, sem contar. */
    fun current(key: String, windowSeconds: Long): Int =
        jdbc.sql(
            """SELECT hits FROM rate_limits
               WHERE key = :k AND window_start = date_bin(make_interval(secs => :w), now(), TIMESTAMPTZ 'epoch')""",
        ).param("k", key).param("w", windowSeconds.toDouble()).query { rs, _ -> rs.getInt(1) }.optional().orElse(0)

    fun reset(key: String) {
        jdbc.sql("DELETE FROM rate_limits WHERE key = :k").param("k", key).update()
    }

    @Scheduled(fixedDelay = 600_000, initialDelay = 120_000)
    fun purge() {
        try {
            jdbc.sql("DELETE FROM rate_limits WHERE window_start < now() - interval '1 hour'").update()
        } catch (e: Exception) {
            log.warn("event=rate_limits_purge_failed", e)
        }
    }
}
