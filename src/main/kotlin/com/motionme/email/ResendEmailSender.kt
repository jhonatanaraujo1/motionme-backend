package com.motionme.email

import com.google.gson.Gson
import com.motionme.config.AppProperties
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
    private val apiKey = props.email.resendApiKey
    private val from = props.email.from
    private val gson = Gson()
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()

    init {
        require(apiKey.isNotBlank()) { "RESEND_API_KEY is required when EMAIL_PROVIDER=resend" }
    }

    override fun send(to: String, subject: String, text: String) {
        val body = gson.toJson(mapOf("from" to from, "to" to listOf(to), "subject" to subject, "text" to text))
        val request = HttpRequest.newBuilder(URI.create("https://api.resend.com/emails"))
            .timeout(Duration.ofSeconds(10))
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() in 200..299) { "Resend responded HTTP ${response.statusCode()}" }
    }
}
