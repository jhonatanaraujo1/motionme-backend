package com.motionme.email

import com.motionme.config.AppProperties
import com.motionme.ops.EmailLog
import org.slf4j.LoggerFactory
import org.springframework.core.env.Environment
import org.springframework.core.env.Profiles
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service

/**
 * Envio SEMPRE assincrono: o tempo de resposta do cadastro/reenvio nao pode revelar se o e-mail existe
 * (enviar ou nao enviar mudaria a latencia). Falha de envio e logada, nunca vaza ao cliente.
 */
@Service
class EmailService(private val sender: EmailSender, props: AppProperties, private val history: EmailLog) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val site = props.publicUrl.trimEnd('/')
    private val messages = EmailMessages(props.brandName, site, canReply = ResendEmailSender.isValidFrom(ResendEmailSender.normalizeFrom(props.email.replyTo)))
    private val template = EmailTemplate(props.brandName, site)

    fun sendVerification(to: String, token: String) = message("VERIFICATION", to, messages.verification(token))

    fun sendAlreadyRegistered(to: String) = message("ALREADY_REGISTERED", to, messages.alreadyRegistered())

    /** Codigo de 6 digitos para repor a palavra-passe: curto, uso unico, 15 minutos. */
    fun sendPasswordResetCode(to: String, code: String) = message("PASSWORD_RESET", to, messages.passwordResetCode(code))

    fun sendPasswordChanged(to: String) = message("PASSWORD_CHANGED", to, messages.passwordChanged())

    fun sendPurchaseConfirmation(to: String, paymentId: java.util.UUID, coins: Int, amountCents: Int, currency: String, waiverAt: java.time.Instant?) =
        message("PURCHASE", to, messages.purchase(paymentId, coins, amountCents, currency, waiverAt))

    fun sendVideoReady(to: String) = message("VIDEO_READY", to, messages.videoReady())

    /** Alerta interno para o fundador. Sem dados pessoais. So texto. */
    fun sendOpsAlert(to: String, subject: String, text: String) = async("OPS_ALERT", to, subject, text, null)

    private fun message(kind: String, to: String, c: EmailContent) = async(kind, to, c.subject, template.text(c), template.html(c))

    private fun async(kind: String, to: String, subject: String, text: String, html: String?) {
        Thread.ofVirtual().name("email-send").start {
            try {
                sender.send(to, subject, text, html)
                history.record(kind, to, null)
            } catch (e: Exception) {
                log.error("Failed to send '{}' e-mail: {}", subject, e.message)
                history.record(kind, to, e.message ?: e.javaClass.simpleName)
            }
        }
    }
}

/** Em producao o e-mail real e obrigatorio: sem ele ninguem consegue verificar a conta (e `log` vazaria tokens). */
@Component
class EmailConfigGuard(env: Environment, props: AppProperties) {
    init {
        if (env.acceptsProfiles(Profiles.of("prod"))) {
            check(props.email.provider == "resend") { "EMAIL_PROVIDER must be 'resend' in prod" }
        }
    }
}
