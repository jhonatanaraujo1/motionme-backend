package com.motionme.service

import com.motionme.email.EmailService
import com.motionme.exception.BadRequestException
import com.motionme.exception.EmailNotVerifiedException
import com.motionme.exception.TooManyRequestsException
import com.motionme.exception.UnauthorizedException
import com.motionme.security.LoginAttemptLimiter
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

private data class UserRow(val id: UUID, val verified: Boolean)

/** Dados ja validados e normalizados (ver PtValidators). */
data class RegistrationProfile(val fullName: String, val phone: String?, val nif: String?, val marketing: Boolean)

const val TERMS_VERSION = "t1"
private const val MAX_REGISTER_MAILS_PER_HOUR = 5

@Service
class AuthService(
    private val jdbc: JdbcClient,
    private val encoder: PasswordEncoder,
    private val limiter: LoginAttemptLimiter,
    private val emails: EmailService,
    private val sessions: RefreshTokenService,
    private val resetBudget: com.motionme.security.RateLimitStore,
    private val devPolicy: com.motionme.security.DevAuthPolicy,
) {
    // Hash descartavel: mantem o tempo de resposta do login igual quando o e-mail nao existe.
    private val dummyHash: String = encoder.encode("not-a-real-password")!!
    private val random = SecureRandom()

    /**
     * Cadastro com resposta UNIFORME (anti-enumeracao): o chamador recebe a mesma resposta exista o e-mail ou
     * nao, o hash bcrypt e sempre calculado (mesmo custo) e o e-mail e enviado de forma assincrona.
     * Nao devolve JWT: a conta so autentica depois de verificar o e-mail.
     */
    @Transactional
    fun register(email: String, password: String, profile: RegistrationProfile): Boolean {
        checkPasswordPolicy(password, email)

        val address = email.trim()
        val hash = encoder.encode(password)!! // sempre, para igualar o tempo de resposta
        val id = UUID.randomUUID()
        // ON CONFLICT em vez de capturar excecao: um erro de constraint abortaria a transacao do Postgres.
        val inserted = jdbc.sql(
            """INSERT INTO users (id, email, password_hash, full_name, phone, nif, terms_version, terms_accepted_at,
                                  adult_declared_at, marketing_opt_in_at)
               VALUES (:id, :e, :p, :n, :ph, :nif, :tv, now(), now(), CASE WHEN :mk THEN now() END)
               ON CONFLICT (lower(email)) DO NOTHING""",
        ).param("id", id).param("e", address).param("p", hash).param("n", profile.fullName).param("ph", profile.phone)
            .param("nif", profile.nif).param("tv", TERMS_VERSION).param("mk", profile.marketing).update()

        if (inserted == 1) {
            jdbc.sql("INSERT INTO wallets (user_id) VALUES (:id)").param("id", id).update()
            if (devPolicy.autoVerifyEmail) return verifyNow(id, hash)
            issueAndSendToken(id, address, hash, force = true)
            return false
        }
        val existing = findUser(address) ?: return false
        if (existing.verified) {
            if (mailBudgetLeft(address)) emails.sendAlreadyRegistered(address)
        } else if (devPolicy.autoVerifyEmail) {
            return verifyNow(existing.id, hash) // dev: quem tentou registar antes pode repetir e entrar
        } else {
            // SEC-10 (pre-hijacking): a senha deste registo viaja com o token enviado AO DONO do email; quem prova o email define a senha.
            // Um registo anterior de terceiro nao fixa a senha da conta. Sem cooldown de 60 s aqui (a senha nova tem de ter o seu token),
            // mas com teto POR DESTINATARIO (SEC-11): o limite por IP sozinho nao impede bombardear a caixa de alguem com varios IPs.
            if (mailBudgetLeft(address)) issueAndSendToken(existing.id, address, hash, force = true)
        }
        return false
    }

    /** SEC-11: no maximo 5 emails por hora, por destinatario, em tentativas de registo repetidas (resposta HTTP continua uniforme). */
    private fun mailBudgetLeft(address: String): Boolean =
        resetBudget.hit("regmail:" + sha256(address.lowercase()), 3600) <= MAX_REGISTER_MAILS_PER_HOUR

    /** DEV (DevAuthPolicy): marca o email como verificado e fixa a senha deste registo. */
    private fun verifyNow(userId: UUID, hash: String): Boolean {
        jdbc.sql("UPDATE users SET email_verified_at = now(), password_hash = :p WHERE id = :id").param("p", hash).param("id", userId).update()
        return true
    }

    /** Reenvio: resposta uniforme; so age sobre contas existentes e ainda nao verificadas. */
    @Transactional
    fun resendVerification(email: String) {
        val address = email.trim()
        val user = findUser(address) ?: return
        if (!user.verified) {
            // Reenvio carrega a ultima senha pendente (a do registo mais recente).
            val pending = jdbc.sql("SELECT pending_password_hash FROM email_verification_tokens WHERE user_id = :u AND pending_password_hash IS NOT NULL ORDER BY created_at DESC LIMIT 1")
                .param("u", user.id).query { rs, _ -> rs.getString(1) }.optional().orElse(null)
            issueAndSendToken(user.id, address, pending)
        }
    }

    /** Consome o token (uso unico, 24h) e marca o e-mail como verificado. Mensagem unica para qualquer falha. */
    @Transactional
    fun verifyEmail(token: String) {
        val userId = jdbc.sql(
            """UPDATE email_verification_tokens SET used_at = now()
               WHERE token_hash = :h AND used_at IS NULL AND expires_at > now() RETURNING user_id, pending_password_hash""",
        ).param("h", sha256(token)).query { rs, _ -> rs.getObject(1, UUID::class.java) to rs.getString(2) }.optional()
            .orElseThrow { BadRequestException("Invalid or expired token", "INVALID_TOKEN") }
        // So uma conta ainda nao verificada recebe a senha pendente (o token nunca troca a senha de uma conta ativa).
        jdbc.sql(
            """UPDATE users SET email_verified_at = now(), password_hash = COALESCE(:p, password_hash)
               WHERE id = :id AND email_verified_at IS NULL""",
        ).param("p", userId.second).param("id", userId.first).update()
    }

    // Sem @Transactional de proposito: o limitador grava a falha em autocommit (um rollback por causa do 401 a apagaria).
    fun login(email: String, password: String): Session {
        limiter.checkAllowed(email)
        val row = jdbc.sql("SELECT id, password_hash, email_verified_at IS NOT NULL FROM users WHERE lower(email) = lower(:e)")
            .param("e", email.trim())
            .query { rs, _ -> Triple(rs.getObject(1, UUID::class.java), rs.getString(2), rs.getBoolean(3)) }
            .optional().orElse(null)
        val ok = encoder.matches(password, row?.second ?: dummyHash)
        if (row == null || !ok) {
            limiter.recordFailure(email)
            throw UnauthorizedException("Invalid credentials")
        }
        // So revelado a quem provou conhecer a senha: nao permite enumerar e-mails.
        // DEV (DevAuthPolicy): contas criadas antes da flag ficam utilizaveis ao provar a senha. Nunca em producao (o boot recusa a flag).
        if (!row.third && devPolicy.autoVerifyEmail) {
            jdbc.sql("UPDATE users SET email_verified_at = now() WHERE id = :id AND email_verified_at IS NULL").param("id", row.first).update()
        } else if (!row.third) throw EmailNotVerifiedException()
        limiter.reset(email)
        return sessions.start(row.first)
    }

    /**
     * Esqueci a senha: resposta UNIFORME (existe ou nao). Codigo de 6 digitos, valido 15 min, uso unico, 5 tentativas.
     * Cooldown de 60 s por conta: nao serve para bombardear a caixa de entrada de ninguem.
     */
    @Transactional
    fun forgotPassword(email: String) {
        val address = email.trim()
        // SEC-05: o mesmo custo (1 bcrypt) exista a conta ou nao, antes de qualquer ramo.
        encoder.matches("x", dummyHash)
        val user = findUser(address) ?: return
        val recent = jdbc.sql(
            "SELECT count(*) FROM password_reset_codes WHERE user_id = :u AND created_at > now() - interval '60 seconds'",
        ).param("u", user.id).query { rs, _ -> rs.getLong(1) }.single()
        if (recent > 0) return
        val code = "%06d".format(random.nextInt(1_000_000))
        jdbc.sql("UPDATE password_reset_codes SET used_at = now() WHERE user_id = :u AND used_at IS NULL").param("u", user.id).update()
        jdbc.sql(
            "INSERT INTO password_reset_codes (user_id, code_hash, expires_at) VALUES (:u, :h, now() + interval '15 minutes')",
        ).param("u", user.id).param("h", codeHash(user.id, code)).update()
        emails.sendPasswordResetCode(address, code)
    }

    /**
     * Valida o codigo e define a nova senha. Mensagem unica para qualquer falha. Cada tentativa errada conta
     * (noRollbackFor: o contador tem de ser gravado mesmo respondendo 400). Sucesso revoga TODAS as sessoes.
     */
    @Transactional(noRollbackFor = [com.motionme.exception.ApiException::class])
    fun resetPassword(email: String, code: String, newPassword: String) {
        checkPasswordPolicy(newPassword, email)
        val invalid = BadRequestException("Invalid or expired code", "INVALID_RESET_CODE")
        encoder.matches("x", dummyHash) // SEC-05: custo igual para conta existente e inexistente
        val user = findUser(email.trim()) ?: throw invalid
        // SEC-01: orcamento POR CONTA (todas as tentativas de todos os codigos): 10 por hora, independente do IP.
        if (resetBudget.hit("reset:" + sha256(user.id.toString()), 3600) > 10) throw TooManyRequestsException("Too many attempts, try again later")
        // SEC-01: o teto de 5 tentativas tem de valer ATOMICAMENTE (WHERE externo), senao palpites paralelos ultrapassam-no.
        val row = jdbc.sql(
            """UPDATE password_reset_codes SET attempts = attempts + 1
               WHERE attempts < 5 AND used_at IS NULL AND expires_at > now()
                 AND id = (SELECT id FROM password_reset_codes WHERE user_id = :u AND used_at IS NULL
                           AND expires_at > now() AND attempts < 5 ORDER BY created_at DESC LIMIT 1)
               RETURNING id, code_hash""",
        ).param("u", user.id).query { rs, _ -> rs.getObject(1, UUID::class.java) to rs.getString(2) }.optional().orElse(null)
            ?: throw invalid
        if (!MessageDigest.isEqual(row.second.toByteArray(), codeHash(user.id, code).toByteArray())) throw invalid

        jdbc.sql("UPDATE password_reset_codes SET used_at = now() WHERE user_id = :u AND used_at IS NULL").param("u", user.id).update()
        jdbc.sql(
            "UPDATE users SET password_hash = :p, email_verified_at = COALESCE(email_verified_at, now()) WHERE id = :id",
        ).param("p", encoder.encode(newPassword)!!).param("id", user.id).update()
        sessions.revokeAllForUser(user.id)
        limiter.reset(email)
        emails.sendPasswordChanged(email.trim())
    }

    private fun codeHash(userId: UUID, code: String) = sha256("$userId:$code")

    private fun findUser(email: String): UserRow? =
        jdbc.sql("SELECT id, email_verified_at IS NOT NULL FROM users WHERE lower(email) = lower(:e)").param("e", email)
            .query { rs, _ -> UserRow(rs.getObject(1, UUID::class.java), rs.getBoolean(2)) }.optional().orElse(null)

    private fun issueAndSendToken(userId: UUID, email: String, pendingHash: String?, force: Boolean = false) {
        // Cooldown de 60s por usuario: impede usar o endpoint para bombardear a caixa de entrada de alguem.
        val recent = jdbc.sql(
            "SELECT count(*) FROM email_verification_tokens WHERE user_id = :u AND created_at > now() - interval '60 seconds'",
        ).param("u", userId).query { rs, _ -> rs.getLong(1) }.single()
        if (recent > 0 && !force) return

        val raw = ByteArray(32).also { random.nextBytes(it) }
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw)
        jdbc.sql(
            "INSERT INTO email_verification_tokens (user_id, token_hash, expires_at, pending_password_hash) VALUES (:u, :h, now() + interval '24 hours', :ph)",
        ).param("u", userId).param("h", sha256(token)).param("ph", pendingHash).update()
        emails.sendVerification(email, token)
    }

    private fun checkPasswordPolicy(password: String, email: String) {
        // bcrypt so usa os primeiros 72 BYTES: recusar em vez de truncar silenciosamente.
        if (password.toByteArray(Charsets.UTF_8).size > 72) throw BadRequestException("Password must be at most 72 bytes", "PASSWORD_TOO_LONG")
        if (password.equals(email.trim(), ignoreCase = true)) throw BadRequestException("Password must not equal the e-mail", "PASSWORD_EQUALS_EMAIL")
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
