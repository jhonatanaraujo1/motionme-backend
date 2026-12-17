package com.motionme.service

import com.motionme.exception.NotFoundException
import com.motionme.exception.TooManyRequestsException
import com.motionme.security.RateLimitStore
import com.motionme.storage.ObjectStorage
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64
import java.util.UUID

data class ShareLink(val token: String)
data class PublicVideo(val videoUrl: String)

/**
 * Partilha por link (nao e galeria publica): quem tem o link ve esse video, ninguem o encontra por pesquisa.
 * Token de 256 bits; so o hash fica guardado. Sem dados pessoais na resposta publica (nem nome, nem email, nem id do utilizador).
 * Expira com o video (retencao da biblioteca) e pode ser revogado a qualquer momento.
 */
@Service
class ShareService(
    private val jdbc: JdbcClient,
    private val storage: ObjectStorage,
    private val guard: AccountGuard,
    private val limits: RateLimitStore,
) {
    private val rng = SecureRandom()

    /** Cria o link (ou roda o anterior: o link antigo deixa de funcionar). */
    fun create(userId: UUID, jobId: UUID): ShareLink {
        guard.requireNotBlocked(userId)
        val raw = ByteArray(32).also(rng::nextBytes)
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw)
        val n = jdbc.sql(
            """UPDATE generation_jobs SET share_hash = :h, shared_at = now()
               WHERE id = :id AND user_id = :u AND status = 'SUCCEEDED' AND result_key IS NOT NULL AND purged_at IS NULL
                 AND (expires_at IS NULL OR expires_at > now())""",
        ).param("h", hash(token)).param("id", jobId).param("u", userId).update()
        if (n == 0) throw NotFoundException("Video not found or not ready")
        return ShareLink(token)
    }

    fun revoke(userId: UUID, jobId: UUID) {
        val n = jdbc.sql("UPDATE generation_jobs SET share_hash = NULL, shared_at = NULL WHERE id = :id AND user_id = :u")
            .param("id", jobId).param("u", userId).update()
        if (n == 0) throw NotFoundException("Video not found")
    }

    /** Rota publica. Resposta identica (404) para token inexistente, revogado, expirado ou apagado: nao revela o motivo. */
    fun open(token: String, clientIp: String): PublicVideo {
        if (limits.hit("ip:share:$clientIp", 60) > 60) throw TooManyRequestsException()
        if (token.length != 43 || !token.all { it.isLetterOrDigit() || it == '-' || it == '_' }) throw NotFoundException("Not found")
        val key = jdbc.sql(
            """SELECT j.result_key FROM generation_jobs j JOIN users u ON u.id = j.user_id
               WHERE j.share_hash = :h AND j.status = 'SUCCEEDED' AND j.result_key IS NOT NULL AND j.purged_at IS NULL
                 AND (j.expires_at IS NULL OR j.expires_at > now()) AND u.deleted_at IS NULL AND u.blocked_at IS NULL""",
        ).param("h", hash(token)).query { rs, _ -> rs.getString(1) }.optional().orElseThrow { NotFoundException("Not found") }
        return PublicVideo(storage.presignGet(key, Duration.ofHours(1)))
    }

    private fun hash(token: String) = MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }
}
