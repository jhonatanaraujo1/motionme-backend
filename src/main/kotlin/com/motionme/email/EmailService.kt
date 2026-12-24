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
class EmailService(private val sender: EmailSender, private val props: AppProperties, private val history: EmailLog) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun sendVerification(to: String, token: String) = async("VERIFICATION", to, "Confirme o seu email - ${props.brandName}") {
        """Olá!

Para ativar a sua conta no ${props.brandName}, confirme o seu email:
${props.publicUrl.trimEnd('/')}/verify-email?token=$token

O link vale 24 horas e só pode ser usado uma vez.
Se não criou esta conta, ignore este email."""
    }

    fun sendAlreadyRegistered(to: String) = async("ALREADY_REGISTERED", to, "Tentativa de registo - ${props.brandName}") {
        """Olá!

Alguém tentou criar uma conta no ${props.brandName} com este email, que já tem registo.
Se foi você, basta entrar: ${props.publicUrl.trimEnd('/')}/
Se esqueceu a palavra-passe, use "Esqueci a palavra-passe" no ecrã de entrada.
Se não foi, ignore esta mensagem: a sua conta continua segura."""
    }

    /** Codigo de 6 digitos para repor a palavra-passe: curto, uso unico, 15 minutos. */
    fun sendPasswordResetCode(to: String, code: String) = async("PASSWORD_RESET", to, "O seu código para repor a palavra-passe - ${props.brandName}") {
        """Olá!

O seu código para repor a palavra-passe do ${props.brandName} é:

$code

Vale 15 minutos e só pode ser usado uma vez. Nunca o partilhe com ninguém: a equipa ${props.brandName} nunca lho pede.
Se não pediu isto, ignore este email: a sua palavra-passe não foi alterada."""
    }

    fun sendPasswordChanged(to: String) = async("PASSWORD_CHANGED", to, "A sua palavra-passe foi alterada - ${props.brandName}") {
        """Olá!

A palavra-passe da sua conta ${props.brandName} foi alterada e todas as sessões foram terminadas.
Se não foi você, reponha a palavra-passe de imediato com "Esqueci a palavra-passe" e responda a este email."""
    }

    /** Confirmacao da compra + renuncia ao direito de livre resolucao em suporte duradouro (DL 24/2014). */
    fun sendPurchaseConfirmation(to: String, paymentId: java.util.UUID, coins: Int, amountCents: Int, currency: String, waiverAt: java.time.Instant?) =
        async("PURCHASE", to, "Confirmação da compra - ${props.brandName}") {
            val price = "%d,%02d %s".format(amountCents / 100, amountCents % 100, currency.trim().uppercase())
            """Olá!

Confirmamos a sua compra no ${props.brandName}:
- Pedido: $paymentId
- $coins moedas
- Preço: $price (IVA incluído)
- Moedas creditadas de imediato na sua conta.

Ao comprar, pediu expressamente que o fornecimento deste conteúdo digital começasse de imediato e reconheceu que, uma vez fornecido, perde o direito de livre resolução de 14 dias${waiverAt?.let { " (aceite em $it)" } ?: ""}.

As moedas não expiram. Os vídeos gerados ficam na sua biblioteca durante 90 dias.
Dúvidas: responda a este email. Também pode recorrer ao Livro de Reclamações Eletrónico: https://www.livroreclamacoes.pt"""
        }

    /** Mensagem de servico (nao e marketing): o pedido do utilizador ficou pronto. Sem imagem, sem anexo, so o link. */
    fun sendVideoReady(to: String) = async("VIDEO_READY", to, "O seu vídeo está pronto - ${props.brandName}") {
        """Olá!

O vídeo que pediu no ${props.brandName} está pronto:
${props.publicUrl.trimEnd('/')}/videos

Fica na sua biblioteca durante 90 dias. Descarregue-o antes de expirar.
Não quer receber este aviso? Desative-o em Conta > Notificações."""
    }

    /** Alerta interno para o fundador. Sem dados pessoais. */
    fun sendOpsAlert(to: String, subject: String, text: String) = async("OPS_ALERT", to, subject) { text }

    private fun async(kind: String, to: String, subject: String, body: () -> String) {
        val text = body()
        Thread.ofVirtual().name("email-send").start {
            try {
                sender.send(to, subject, text)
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
