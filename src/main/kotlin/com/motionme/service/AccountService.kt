package com.motionme.service

import com.motionme.dto.ProfileResponse
import com.motionme.exception.BadRequestException
import com.motionme.exception.NotFoundException
import com.motionme.exception.UnauthorizedException
import com.motionme.email.EmailService
import com.motionme.security.LoginAttemptLimiter
import com.motionme.storage.ObjectStorage
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.SecureRandom
import java.time.Instant
import java.util.UUID

/**
 * Perfil e direitos do titular (RGPD): retificacao (PUT), acesso/portabilidade (export) e apagamento (anonimizacao).
 * O apagamento NAO remove o ledger nem os pagamentos: obrigacao fiscal/contabilistica (conservacao 10 anos);
 * ficam ligados a um utilizador anonimizado, sem nome, email, telefone, NIF nem ficheiros.
 */
@Service
class AccountService(
    private val jdbc: JdbcClient,
    private val encoder: PasswordEncoder,
    private val sessions: RefreshTokenService,
    private val limiter: LoginAttemptLimiter,
    private val emails: EmailService,
    private val storage: ObjectStorage,
    private val tx: org.springframework.transaction.support.TransactionTemplate,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val random = SecureRandom()

    fun profile(userId: UUID): ProfileResponse =
        jdbc.sql(
            """SELECT email, full_name, phone, nif, marketing_opt_in_at IS NOT NULL, email_verified_at IS NOT NULL, created_at, notify_ready
               FROM users WHERE id = :id AND deleted_at IS NULL""",
        ).param("id", userId).query { rs, _ ->
            ProfileResponse(
                rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)?.trim(),
                rs.getBoolean(5), rs.getBoolean(6), rs.getTimestamp(7).toInstant(), rs.getBoolean(8),
            )
        }.optional().orElseThrow { NotFoundException("User not found") }

    fun setNotifyReady(userId: UUID, on: Boolean) {
        jdbc.sql("UPDATE users SET notify_ready = :v WHERE id = :id AND deleted_at IS NULL").param("v", on).param("id", userId).update()
    }

    @Transactional
    fun update(userId: UUID, fullName: String, phone: String?, nif: String?, marketing: Boolean): ProfileResponse {
        val name = PtValidators.fullName(fullName)
        val ph = PtValidators.phone(phone)
        val tax = PtValidators.nif(nif)
        val n = jdbc.sql(
            """UPDATE users SET full_name = :n, phone = :p, nif = :t,
                 marketing_opt_in_at = CASE WHEN :m THEN COALESCE(marketing_opt_in_at, now()) END
               WHERE id = :id AND deleted_at IS NULL""",
        ).param("n", name).param("p", ph).param("t", tax).param("m", marketing).param("id", userId).update()
        if (n == 0) throw NotFoundException("User not found")
        return profile(userId)
    }

    /** Sem @Transactional: o limitador grava a falha em autocommit (ver AuthService.login). */
    fun changePassword(userId: UUID, current: String, newPassword: String) {
        val (email, hash) = credentials(userId)
        limiter.checkAllowed(email)
        if (!encoder.matches(current, hash)) {
            limiter.recordFailure(email)
            throw UnauthorizedException("Invalid credentials")
        }
        if (newPassword.toByteArray(Charsets.UTF_8).size > 72) throw BadRequestException("Password must be at most 72 bytes", "PASSWORD_TOO_LONG")
        if (newPassword.equals(email, ignoreCase = true)) throw BadRequestException("Password must not equal the e-mail", "PASSWORD_EQUALS_EMAIL")
        jdbc.sql("UPDATE users SET password_hash = :p WHERE id = :id").param("p", encoder.encode(newPassword)!!).param("id", userId).update()
        limiter.reset(email)
        sessions.revokeAllForUser(userId)
        emails.sendPasswordChanged(email)
    }

    /** Dados do titular em formato legivel por maquina (RGPD art. 15/20). */
    fun export(userId: UUID): Map<String, Any?> {
        val p = profile(userId)
        val consents = jdbc.sql("SELECT version, accepted_at FROM consents WHERE user_id = :u ORDER BY accepted_at")
            .param("u", userId).query { rs, _ -> mapOf("version" to rs.getString(1), "acceptedAt" to rs.getTimestamp(2).toInstant()) }.list()
        val ledger = jdbc.sql("SELECT kind, amount, created_at FROM ledger_entries WHERE user_id = :u ORDER BY created_at")
            .param("u", userId).query { rs, _ ->
                mapOf("type" to rs.getString(1), "coins" to rs.getLong(2), "at" to rs.getTimestamp(3).toInstant())
            }.list()
        val jobs = jdbc.sql("SELECT id, status, created_at, expires_at FROM generation_jobs WHERE user_id = :u ORDER BY created_at")
            .param("u", userId).query { rs, _ ->
                mapOf("id" to rs.getObject(1, UUID::class.java), "status" to rs.getString(2),
                    "createdAt" to rs.getTimestamp(3).toInstant(), "expiresAt" to rs.getTimestamp(4)?.toInstant())
            }.list()
        val payments = jdbc.sql("SELECT id, coins, amount_cents, currency, status, created_at, paid_at, withdrawal_waiver_at FROM payments WHERE user_id = :u ORDER BY created_at")
            .param("u", userId).query { rs, _ ->
                mapOf("id" to rs.getObject(1, UUID::class.java), "coins" to rs.getInt(2), "amountCents" to rs.getInt(3),
                    "currency" to rs.getString(4).trim(), "status" to rs.getString(5), "createdAt" to rs.getTimestamp(6).toInstant(),
                    "paidAt" to rs.getTimestamp(7)?.toInstant(), "withdrawalWaiverAt" to rs.getTimestamp(8)?.toInstant())
            }.list()
        val assets = jdbc.sql("SELECT id, kind, created_at, purged_at FROM assets WHERE user_id = :u ORDER BY created_at")
            .param("u", userId).query { rs, _ ->
                mapOf("id" to rs.getObject(1, UUID::class.java), "kind" to rs.getString(2),
                    "uploadedAt" to rs.getTimestamp(3).toInstant(), "deletedAt" to rs.getTimestamp(4)?.toInstant())
            }.list()
        return mapOf("exportedAt" to Instant.now(), "profile" to p, "consents" to consents, "coinMovements" to ledger,
            "payments" to payments, "uploads" to assets, "videos" to jobs)
    }

    /**
     * Apagamento: confirma a senha, apaga os ficheiros (fotos/videos de referencia), anonimiza o utilizador e
     * termina as sessoes. Moedas por usar perdem-se (o ecra avisa antes). Falha ao apagar um ficheiro e logada
     * e NAO impede a anonimizacao (o log registra a chave para nova tentativa manual).
     */
    fun delete(userId: UUID, password: String) {
        val (email, hash) = credentials(userId)
        limiter.checkAllowed(email)
        if (!encoder.matches(password, hash)) {
            limiter.recordFailure(email)
            throw UnauthorizedException("Invalid credentials")
        }
        val keys = jdbc.sql("SELECT storage_key FROM assets WHERE user_id = :u").param("u", userId).query { rs, _ -> rs.getString(1) }.list()
        // Videos finais copiados para o nosso bucket: apagados com a conta (RGPD art. 17). O objeto sai antes de result_key ser limpo.
        jdbc.sql("SELECT id, result_key, cover_count, clean_key FROM generation_jobs WHERE user_id = :u AND (result_key IS NOT NULL OR clean_key IS NOT NULL)").param("u", userId)
            .query { rs, _ -> listOfNotNull(rs.getString(2), rs.getString(4)) + ExportKeys.all(userId, rs.getObject(1, UUID::class.java), rs.getInt(3)) }.list().flatten().forEach { k ->
                runCatching { storage.delete(k) }.onFailure { log.error("event=result_delete_failed user={} key={}", userId, k, it) }
            }
        val failed = keys.count { k ->
            val ok = runCatching { storage.delete(k) }.onFailure { log.error("event=asset_delete_failed user={} key={}", userId, k, it) }.isSuccess
            // Marca so o que foi mesmo apagado; o resto fica para o worker repetir (purgeOldUploads trata utilizadores apagados).
            if (ok) jdbc.sql("UPDATE assets SET purged_at = now() WHERE storage_key = :k").param("k", k).update()
            !ok
        }
        tx.executeWithoutResult { anonymize(userId) }
        sessions.revokeAllForUser(userId)
        limiter.reset(email)
        log.info("event=account_deleted user={} assets={} assets_failed={}", userId, keys.size, failed)
    }

    private fun anonymize(userId: UUID) {
        val junk = ByteArray(24).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        jdbc.sql(
            """UPDATE users SET email = 'deleted+' || id || '@invalid.local', password_hash = :p, full_name = NULL, phone = NULL,
                 nif = NULL, marketing_opt_in_at = NULL, deleted_at = now() WHERE id = :id""",
        ).param("p", encoder.encode(junk)!!).param("id", userId).update()
        // Jobs em curso: falham sem estorno (a conta deixa de existir); o worker nao volta a escrever result_url.
        jdbc.sql("UPDATE generation_jobs SET status = 'FAILED', failure_reason = 'account_deleted', updated_at = now() WHERE user_id = :u AND status IN ('PENDING','PROCESSING')").param("u", userId).update()
        jdbc.sql("UPDATE generation_jobs SET result_url = NULL, result_key = NULL, clean_key = NULL, export_ready_at = NULL, cover_count = 0, scenery_prompt = NULL, script = NULL, purged_at = COALESCE(purged_at, now()) WHERE user_id = :u").param("u", userId).update()
    }

    private fun credentials(userId: UUID): Pair<String, String> =
        jdbc.sql("SELECT email, password_hash FROM users WHERE id = :id AND deleted_at IS NULL").param("id", userId)
            .query { rs, _ -> rs.getString(1) to rs.getString(2) }.optional().orElseThrow { NotFoundException("User not found") }
}
