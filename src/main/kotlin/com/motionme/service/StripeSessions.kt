package com.motionme.service

import com.motionme.config.AppProperties
import com.stripe.exception.StripeException
import com.stripe.model.PaymentIntent
import com.stripe.model.checkout.Session
import com.stripe.net.RequestOptions
import org.springframework.stereotype.Component

/**
 * A conta Stripe e PARTILHADA com outras apps: cada app trata so dos seus eventos. Tudo o que o MotionMe cria no Stripe
 * (sessao de Checkout e payment_intent) leva esta marca nos metadados.
 */
object StripeOrigin {
    const val KEY = "app"
    const val VALUE = "motionme"
}

/** O que o recuperador de pagamentos precisa de uma sessao de Checkout, lido na API do Stripe (nunca de um pedido recebido). */
data class StripeSessionInfo(
    val id: String,
    val clientReferenceId: String?,
    val status: String?,
    val paymentStatus: String?,
    val amountTotal: Long?,
    val currency: String?,
    val paymentIntent: String?,
)

/** Porta para o Stripe: permite testar sem rede. Pode lancar excecao se o Stripe estiver indisponivel. */
interface StripeSessions {
    fun retrieve(sessionId: String): StripeSessionInfo?

    /**
     * De que app e este payment_intent? Devolve o valor do metadado `app` (null = sem marca, ou o Stripe nao o conhece).
     * Usado so quando chega um reembolso/disputa que nao esta nas nossas tabelas, para distinguir "e de outra app" de
     * "e nosso e o credito ainda nao chegou". Lanca excecao se o Stripe estiver indisponivel: quem chama deve deixar o Stripe reenviar.
     */
    fun paymentIntentApp(paymentIntentId: String): String?
}

@Component
class StripeApiSessions(private val props: AppProperties) : StripeSessions {
    private fun options() = RequestOptions.builder().setApiKey(props.stripe.secretKey).build()

    override fun retrieve(sessionId: String): StripeSessionInfo? {
        val s = Session.retrieve(sessionId, options())
        return StripeSessionInfo(s.id, s.clientReferenceId, s.status, s.paymentStatus, s.amountTotal, s.currency, s.paymentIntent)
    }

    override fun paymentIntentApp(paymentIntentId: String): String? = try {
        PaymentIntent.retrieve(paymentIntentId, options()).metadata?.get(StripeOrigin.KEY)
    } catch (e: StripeException) {
        if (e.statusCode == 404) null else throw e // 404 = o Stripe nao o conhece: nao e nosso
    }
}
