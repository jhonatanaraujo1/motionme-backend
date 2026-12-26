package com.motionme.email

interface EmailSender {
    /** [html] null = so texto. Lanca excecao se o provedor recusar. O EmailService trata e loga sem derrubar a requisicao. */
    fun send(to: String, subject: String, text: String, html: String?)
}
