package com.motionme.security

import com.motionme.exception.TooManyRequestsException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.security.MessageDigest

/**
 * Bloqueio temporario por conta apos 5 falhas em 15 min. Independe do IP, entao nao e burlado por X-Forwarded-For
 * nem por botnet. Contadores no Postgres: valem para todas as replicas e sobrevivem a restart do app.
 * Trade-off aceito: terceiro pode travar uma conta por 15 min; nao consegue entrar nela.
 * Chamar fora de transacao (autocommit): a falha precisa ser gravada mesmo quando o login lanca 401.
 */
@Component
class LoginAttemptLimiter(private val store: RateLimitStore) {
    private val log = LoggerFactory.getLogger(javaClass)

    private companion object {
        const val MAX_FAILURES = 5
        const val WINDOW_SECONDS = 15L * 60
    }

    private fun digest(email: String) = MessageDigest.getInstance("SHA-256").digest(email.trim().lowercase().toByteArray())
    // Chave com hash completo (sem e-mail em claro na tabela); tag curta so para correlacionar no log.
    private fun key(email: String) = "login:" + digest(email).joinToString("") { "%02x".format(it) }
    private fun tag(email: String) = digest(email).take(4).joinToString("") { "%02x".format(it) }

    fun checkAllowed(email: String) {
        if (store.current(key(email), WINDOW_SECONDS) >= MAX_FAILURES) {
            log.warn("security.auth.account_locked account={}", tag(email))
            throw TooManyRequestsException("Too many failed attempts, try again later")
        }
    }

    fun recordFailure(email: String) {
        store.hit(key(email), WINDOW_SECONDS)
        log.warn("security.auth.login_failed account={}", tag(email))
    }

    fun reset(email: String) = store.reset(key(email))
}
