package com.motionme.service

import com.motionme.config.AppProperties
import com.stripe.model.checkout.Session
import com.stripe.net.RequestOptions
import org.springframework.stereotype.Component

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

/** Porta para o Stripe: permite testar o recuperador sem rede. Pode lancar excecao se o Stripe estiver indisponivel. */
interface StripeSessions {
    fun retrieve(sessionId: String): StripeSessionInfo?
}

@Component
class StripeApiSessions(private val props: AppProperties) : StripeSessions {
    override fun retrieve(sessionId: String): StripeSessionInfo? {
        val s = Session.retrieve(sessionId, RequestOptions.builder().setApiKey(props.stripe.secretKey).build())
        return StripeSessionInfo(s.id, s.clientReferenceId, s.status, s.paymentStatus, s.amountTotal, s.currency, s.paymentIntent)
    }
}
