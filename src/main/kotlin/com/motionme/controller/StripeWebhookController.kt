package com.motionme.controller

import com.motionme.config.AppProperties
import com.motionme.service.FulfillResult
import com.motionme.service.PaymentService
import com.motionme.service.ReverseResult
import com.stripe.exception.SignatureVerificationException
import com.stripe.model.checkout.Session
import com.stripe.net.Webhook
import org.slf4j.LoggerFactory
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/v1/webhooks")
class StripeWebhookController(
    private val payments: PaymentService,
    private val props: AppProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private companion object {
        const val MAX_PAYLOAD_BYTES = 256 * 1024
    }

    /**
     * Unica rota publica que mexe em saldo. Autenticidade = assinatura Stripe (HMAC) sobre o corpo cru.
     * 4xx so para requisicao invalida; erro interno => 5xx para o Stripe reenviar.
     */
    @PostMapping("/stripe")
    fun stripe(
        request: HttpServletRequest,
        @RequestHeader("Stripe-Signature", required = false) signature: String?,
    ): ResponseEntity<Void> {
        // Rota publica: nao ler corpo ilimitado antes de validar a assinatura (DoS de memoria).
        if (request.contentLengthLong > MAX_PAYLOAD_BYTES) return ResponseEntity.status(413).build()
        val raw = request.inputStream.readNBytes(MAX_PAYLOAD_BYTES + 1)
        if (raw.size > MAX_PAYLOAD_BYTES) return ResponseEntity.status(413).build()
        val payload = String(raw, Charsets.UTF_8)
        val event = try {
            Webhook.constructEvent(payload, signature ?: "", props.stripe.webhookSecret)
        } catch (e: SignatureVerificationException) {
            log.warn("Stripe webhook rejected: invalid signature")
            return ResponseEntity.badRequest().build()
        } catch (e: Exception) {
            return ResponseEntity.badRequest().build()
        }

        if (event.type == "checkout.session.completed" || event.type == "checkout.session.async_payment_succeeded") {
            val session = try {
                event.dataObjectDeserializer.deserializeUnsafe() as Session
            } catch (e: Exception) {
                log.error("Could not deserialize Stripe event {}", event.id, e)
                return ResponseEntity.badRequest().build()
            }
            val paymentId = try {
                UUID.fromString(session.clientReferenceId)
            } catch (e: Exception) {
                log.warn("Stripe event {} without valid client_reference_id", event.id)
                return ResponseEntity.ok().build()
            }
            val result = payments.fulfill(paymentId, session.id, session.amountTotal, session.currency, session.paymentStatus, session.paymentIntent)
            if (result == FulfillResult.MISMATCH || result == FulfillResult.UNKNOWN_PAYMENT) {
                log.error("Stripe event {} payment {} result {} - REVISAO HUMANA NECESSARIA", event.id, paymentId, result)
            }
        } else if (event.type == "checkout.session.expired" || event.type == "checkout.session.async_payment_failed") {
            // Multibanco/MB WAY que nunca foi pago ou falhou: fecha o registo (so se ainda CREATED; nunca mexe em saldo).
            val session = runCatching { event.dataObjectDeserializer.deserializeUnsafe() as Session }.getOrNull()
            session?.clientReferenceId?.let { ref -> runCatching { UUID.fromString(ref) }.getOrNull() }?.let { payments.expire(it) }
        } else if (event.type == "charge.refunded") {
            val charge = runCatching { event.dataObjectDeserializer.deserializeUnsafe() as com.stripe.model.Charge }.getOrNull()
            val pi = charge?.paymentIntent
            if (pi == null) {
                log.error("Stripe event {} charge.refunded without payment_intent - REVISAO HUMANA NECESSARIA", event.id)
            } else if (charge.refunded == true) {
                // QA-19: reembolso que chega antes do credito (pi ainda desconhecido) => 503 para o Stripe reenviar.
                if (payments.reverse(pi, "REFUNDED") == ReverseResult.NOT_FOUND) return ResponseEntity.status(503).build()
            } else {
                log.error("Stripe event {} PARTIAL refund on payment_intent {} - REVISAO HUMANA NECESSARIA", event.id, pi)
            }
        } else if (event.type == "charge.dispute.created") {
            val dispute = runCatching { event.dataObjectDeserializer.deserializeUnsafe() as com.stripe.model.Dispute }.getOrNull()
            val pi = dispute?.paymentIntent
            if (pi != null) {
                if (payments.reverse(pi, "DISPUTED") == ReverseResult.NOT_FOUND) return ResponseEntity.status(503).build()
            } else log.error("Stripe event {} dispute without payment_intent - REVISAO HUMANA NECESSARIA", event.id)
        }
        return ResponseEntity.ok().build()
    }
}
