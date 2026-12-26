package com.motionme.email

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.motionme.config.AppProperties
import com.motionme.config.SiteAddress
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** Producao: envio via API do Resend. Chave so por env (RESEND_API_KEY). */
@Component
@ConditionalOnProperty(prefix = "app.email", name = ["provider"], havingValue = "resend")
class ResendEmailSender(props: AppProperties) : EmailSender {
    private val log = LoggerFactory.getLogger(javaClass)
    private val apiKey = props.email.resendApiKey
    // EMAIL_FROM por preencher: o remetente sai do dominio do site (null em vercel.app, onde nao se pode enviar).
    private val from = normalizeFrom(props.email.from).let { if (isValidFrom(it)) it else SiteAddress.sender(props.publicUrl, props.brandName) ?: it }
    internal val sender: String get() = from
    // Opcional: a caixa onde caem as respostas dos clientes. Um valor mal escrito e ignorado (o Resend recusava o email inteiro).
    private val replyTo = normalizeFrom(props.email.replyTo).takeIf { isValidFrom(it) }
    private val gson = Gson()
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()

    init {
        require(apiKey.isNotBlank()) { "RESEND_API_KEY is required when EMAIL_PROVIDER=resend" }
        // O remetente nao e segredo (vai em todos os emails) e e a causa n.1 de "todos os envios falham": fica a vista no arranque.
        log.info("event=email_sender provider=resend from=\"{}\" valid={} cleaned={}", from, isValidFrom(from), from != props.email.from)
        if (!isValidFrom(from)) {
            // Nao derruba a app (os videos continuam a funcionar), mas grita: sem email ninguem novo consegue confirmar a conta.
            log.error("event=email_from_invalid EMAIL_FROM must be 'email@domain' or 'Name <email@domain>': every e-mail will be rejected")
        }
        if (replyTo == null && props.email.replyTo.isNotBlank()) log.error("event=email_reply_to_invalid EMAIL_REPLY_TO is not an e-mail address: ignored")
    }

    override fun send(to: String, subject: String, text: String, html: String?) {
        val body = gson.toJson(payload(from, replyTo, to, subject, text, html))
        val request = HttpRequest.newBuilder(URI.create("https://api.resend.com/emails"))
            .timeout(Duration.ofSeconds(10))
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() in 200..299) { describeError(response.statusCode(), response.body()) }
    }

    companion object {
        private val ADDRESS = "[^<>@\\s\"',;]+@[^<>@\\s\"',;]+\\.[^<>@\\s\"',;]+"
        private val VALID_FROM = Regex("^(?:$ADDRESS|[^<>@]*<$ADDRESS>)$")
        private val ANY_ADDRESS = Regex("[^\\s<>\"'`(),;:]+@[^\\s<>\"'`(),;:]+")

        fun payload(from: String, replyTo: String?, to: String, subject: String, text: String, html: String?): Map<String, Any> = buildMap {
            put("from", from)
            put("to", listOf(to))
            put("subject", subject)
            put("text", text)
            if (html != null) put("html", html)
            if (replyTo != null) put("reply_to", replyTo)
        }

        /** Espacos e aspas a envolver o valor inteiro (erro tipico ao colar numa variavel de ambiente) saem. */
        fun normalizeFrom(raw: String): String {
            var v = raw.trim()
            while (v.length >= 2 && (v.first() == '"' && v.last() == '"' || v.first() == '\'' && v.last() == '\'')) {
                v = v.substring(1, v.length - 1).trim()
            }
            return v
        }

        fun isValidFrom(value: String): Boolean = VALID_FROM.matches(value)

        /** A razao que o Resend da (nome e mensagem), sem enderecos de email (o erro vai para os logs). */
        fun describeError(status: Int, body: String?): String {
            val reason = runCatching {
                val o = JsonParser.parseString(body ?: "").asJsonObject
                listOfNotNull(o.get("name")?.asString, o.get("message")?.asString).joinToString(": ")
            }.getOrNull().orEmpty()
            val safe = ANY_ADDRESS.replace(reason, "***@***").replace('\n', ' ').take(200)
            return if (safe.isBlank()) "Resend responded HTTP $status" else "Resend responded HTTP $status ($safe)"
        }
    }
}
