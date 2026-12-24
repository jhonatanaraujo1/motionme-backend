package com.motionme.ops

import com.google.gson.Gson
import com.motionme.config.AppProperties
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * Alertas no telemovel do fundador. Sem OPS_TELEGRAM_BOT_TOKEN e OPS_TELEGRAM_CHAT_ID fica desligado. So leva o que o
 * OpsAlerts ja escreve (contagens, nunca dados de clientes). O URL contem o token: nunca vai para o log.
 */
@Component
class TelegramNotifier(props: AppProperties) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val token = props.ops.telegramBotToken.trim()
    private val chat = props.ops.telegramChatId.trim()
    private val base = props.ops.telegramUrl.trimEnd('/')
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
    private val gson = Gson()

    val enabled: Boolean get() = token.isNotEmpty() && chat.isNotEmpty()

    init {
        require(base.startsWith("https://") || base.startsWith("http://127.0.0.1:")) { "app.ops.telegram-url must be https (or 127.0.0.1 in tests)" }
    }

    fun send(text: String) {
        if (!enabled) return
        Thread.ofVirtual().name("telegram-send").start {
            try {
                val body = gson.toJson(mapOf("chat_id" to chat, "text" to text.take(3900), "disable_web_page_preview" to true))
                val request = HttpRequest.newBuilder(URI.create("$base/bot$token/sendMessage")).timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build()
                val status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
                if (status !in 200..299) log.warn("event=telegram_rejected status={}", status)
            } catch (e: Exception) {
                log.warn("event=telegram_failed reason={}", e.javaClass.simpleName)
            }
        }
    }
}
