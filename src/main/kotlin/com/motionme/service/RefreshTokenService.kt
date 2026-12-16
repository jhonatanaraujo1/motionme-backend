package com.motionme.service

import com.motionme.config.AppProperties
import com.motionme.exception.UnauthorizedException
import com.motionme.security.JwtService
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.OffsetDateTime
import java.util.Base64
import java.util.UUID

data class Session(val accessToken: String, val refreshToken: String)

/**
 * Sessao = access token JWT curto (stateless) + refresh token opaco, de uso unico, com rotacao e deteccao de reuso.
 *  - o refresh token e 32 bytes aleatorios; so o SHA-256 vai ao banco (vazamento do banco nao da sessao);
 *  - cada refresh consome o token (UPDATE atomico ... used_at IS NULL, sem corrida) e emite outro da mesma familia;
 *  - token ja consumido reapresentado = replay/roubo: a familia INTEIRA e revogada (ladrao e dono perdem a sessao);
 *  - janela por token (inatividade) + teto absoluto da familia; logout revoga a familia.
 * Limite conhecido: o access token ja emitido vale ate expirar (ttl curto); revogacao e imediata so para o refresh.
 */
@Service
class RefreshTokenService(
    private val jdbc: JdbcClient,
    private val jwt: JwtService,
    props: AppProperties,
) {
    private val log = LoggerFactory.getLogger("security")
    private val random = SecureRandom()
    private val idleDays = props.jwt.refreshIdleDays
    private val maxDays = props.jwt.refreshMaxDays

    @Transactional
    fun start(userId: UUID): Session {
        val familyExpires = OffsetDateTime.now().plusDays(maxDays)
        return issue(userId, UUID.randomUUID(), familyExpires)
    }

    /** noRollbackFor: a revogacao da familia por reuso PRECISA ser gravada mesmo respondendo 401. */
    @Transactional(noRollbackFor = [UnauthorizedException::class])
    fun rotate(raw: String): Session {
        val h = hash(raw) ?: throw invalid()
        val live = jdbc.sql(
            """UPDATE refresh_tokens SET used_at = now()
               WHERE token_hash = :h AND used_at IS NULL AND revoked_at IS NULL
                 AND expires_at > now() AND family_expires_at > now()
               RETURNING user_id, family_id, family_expires_at""",
        ).param("h", h).query { rs, _ ->
            Triple(rs.getObject(1, UUID::class.java), rs.getObject(2, UUID::class.java), rs.getObject(3, OffsetDateTime::class.java))
        }.optional().orElse(null)

        if (live == null) {
            val reused = jdbc.sql("SELECT user_id, family_id FROM refresh_tokens WHERE token_hash = :h AND used_at IS NOT NULL")
                .param("h", h).query { rs, _ -> rs.getObject(1, UUID::class.java) to rs.getObject(2, UUID::class.java) }
                .optional().orElse(null)
            if (reused != null) {
                val n = revokeFamily(reused.second)
                log.warn("event=refresh_token_reuse user={} family={} revoked={}", reused.first, reused.second, n)
            }
            throw invalid()
        }
        return issue(live.first, live.second, live.third)
    }

    /** Idempotente e sem oraculo: token desconhecido tambem "funciona". */
    @Transactional
    fun revoke(raw: String) {
        val h = hash(raw) ?: return
        jdbc.sql("SELECT family_id FROM refresh_tokens WHERE token_hash = :h").param("h", h)
            .query { rs, _ -> rs.getObject(1, UUID::class.java) }.optional().ifPresent { revokeFamily(it) }
    }

    /** Mudanca/reposicao de senha e apagamento de conta: derruba todas as sessoes (refresh) do utilizador. */
    @Transactional
    fun revokeAllForUser(userId: UUID): Int =
        jdbc.sql("UPDATE refresh_tokens SET revoked_at = now() WHERE user_id = :u AND revoked_at IS NULL").param("u", userId).update()

    @Scheduled(fixedDelay = 3_600_000, initialDelay = 60_000)
    fun purgeExpired() {
        try {
            val n = jdbc.sql("DELETE FROM refresh_tokens WHERE family_expires_at < now() - interval '1 day'").update()
            if (n > 0) log.info("event=refresh_tokens_purged count={}", n)
        } catch (e: Exception) {
            log.warn("event=refresh_tokens_purge_failed", e)
        }
    }

    private fun issue(userId: UUID, family: UUID, familyExpires: OffsetDateTime): Session {
        val bytes = ByteArray(32).also { random.nextBytes(it) }
        val raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        val idle = OffsetDateTime.now().plusDays(idleDays)
        val expires = if (idle.isBefore(familyExpires)) idle else familyExpires
        jdbc.sql(
            """INSERT INTO refresh_tokens (id, user_id, family_id, token_hash, expires_at, family_expires_at)
               VALUES (:id, :u, :f, :h, :e, :fe)""",
        ).param("id", UUID.randomUUID()).param("u", userId).param("f", family).param("h", hash(raw)!!)
            .param("e", expires).param("fe", familyExpires).update()
        return Session(jwt.issue(userId), raw)
    }

    private fun revokeFamily(family: UUID) =
        jdbc.sql("UPDATE refresh_tokens SET revoked_at = now() WHERE family_id = :f AND revoked_at IS NULL").param("f", family).update()

    /** Formato fixo (43 chars base64url): lixo nem chega ao banco. */
    private fun hash(raw: String): String? {
        if (!FORMAT.matches(raw)) return null
        return MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.US_ASCII)).joinToString("") { "%02x".format(it) }
    }

    private fun invalid() = UnauthorizedException("Invalid refresh token")

    private companion object {
        val FORMAT = Regex("^[A-Za-z0-9_-]{43}$")
    }
}
