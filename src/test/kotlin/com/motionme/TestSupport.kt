package com.motionme

import com.motionme.email.EmailSender
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** Captura os e-mails enviados (substitui o sender real nos testes). */
class CapturingEmailSender : EmailSender {
    data class Mail(val to: String, val subject: String, val text: String, val html: String?)

    val sent = CopyOnWriteArrayList<Mail>()

    override fun send(to: String, subject: String, text: String, html: String?) {
        sent += Mail(to, subject, text, html)
    }

    fun mailsTo(to: String) = sent.filter { it.to.equals(to, ignoreCase = true) }

    /** O envio e assincrono: espera ate [timeoutMs] por um e-mail a partir do n-esimo ja recebido. */
    fun awaitMail(to: String, alreadySeen: Int = 0, timeoutMs: Long = 3000): Mail? {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            mailsTo(to).getOrNull(alreadySeen)?.let { return it }
            Thread.sleep(25)
        }
        return null
    }

    fun tokenOf(mail: Mail): String = mail.text.substringAfter("token=").lines().first().trim()
}

/** IPs unicos por chamada: o limiter por IP e compartilhado no contexto de teste. */
object Ips {
    private val counter = AtomicInteger()
    fun next(): String {
        val c = counter.incrementAndGet()
        return "172.20.${(c / 250) % 250}.${c % 250 + 1}"
    }
}

private val JSON = MediaType.APPLICATION_JSON

fun MockMvc.postJson(path: String, body: String, ip: String = Ips.next()) =
    perform(post(path).contentType(JSON).with { it.remoteAddr = ip; it }.content(body))

/** Fluxo completo: cadastro -> e-mail -> verificacao -> login. Retorna o JWT. */
fun MockMvc.registerVerifyLogin(mailbox: CapturingEmailSender, email: String, password: String = "a-long-enough-pass"): String {
    postJson("/api/v1/auth/register", """{"email":"$email","password":"$password",$REGISTER_REQUIRED}""").andExpect(status().isAccepted)
    val mail = mailbox.awaitMail(email) ?: error("verification e-mail was not sent to $email")
    postJson("/api/v1/auth/verify-email", """{"token":"${mailbox.tokenOf(mail)}"}""").andExpect(status().isNoContent)
    val body = postJson("/api/v1/auth/login", """{"email":"$email","password":"$password"}""")
        .andExpect(status().isOk).andReturn().response.contentAsString
    return body.substringAfter("\"token\":\"").substringBefore("\"")
}

/** Campos obrigatorios do cadastro (nome, termos, maioridade) para os testes que so se importam com email/senha. */
const val REGISTER_REQUIRED = """"fullName":"Ana Silva","acceptTerms":true,"adultDeclared":true"""
