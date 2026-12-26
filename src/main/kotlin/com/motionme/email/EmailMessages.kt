package com.motionme.email

import com.motionme.email.EmailBlock.Button
import com.motionme.email.EmailBlock.Code
import com.motionme.email.EmailBlock.Details
import com.motionme.email.EmailBlock.Link
import com.motionme.email.EmailBlock.Note
import com.motionme.email.EmailBlock.Paragraph
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * O que cada email diz.
 * [canReply]: so se pede "responda a este email" quando ha mesmo uma caixa que recebe (EMAIL_REPLY_TO); sem ela a resposta perdia-se.
 */
class EmailMessages(private val brand: String, private val site: String, private val canReply: Boolean) {

    fun verification(token: String) = EmailContent(
        subject = "Confirme o seu email - $brand",
        title = "Falta só *confirmar* o seu email",
        preview = "Um toque e a sua conta fica ativa. O link vale 24 horas.",
        blocks = listOf(
            Paragraph("Para ativar a sua conta no $brand, confirme que este email é seu."),
            Button("Confirmar o meu email", "$site/verify-email?token=$token", showUrl = true),
            Note("O link vale 24 horas e só pode ser usado uma vez. Se não criou esta conta, ignore este email."),
        ),
        footer = footer("Recebeu este email porque alguém criou uma conta com este endereço."),
    )

    fun alreadyRegistered() = EmailContent(
        subject = "Já tem conta no $brand",
        title = "Este email já tem *conta*",
        preview = "Não precisa de criar outra: basta entrar.",
        blocks = listOf(
            Paragraph("Alguém tentou criar uma conta no $brand com este email, mas ele já está registado. Se foi você, basta entrar."),
            Button("Entrar na minha conta", "$site/"),
            Link("Não se lembra da palavra-passe? ", "Criar uma nova", "$site/esqueci-palavra-passe"),
            Note("Se não foi você, ignore esta mensagem: a sua conta continua segura."),
        ),
        footer = footer("Recebeu este email por segurança da sua conta."),
    )

    fun passwordResetCode(code: String) = EmailContent(
        subject = "O seu código para repor a palavra-passe - $brand",
        title = "Aqui está o seu *código*",
        preview = "Vale 15 minutos. Nunca o partilhe com ninguém.",
        blocks = listOf(
            Paragraph("Escreva este código no $brand para criar uma palavra-passe nova:"),
            Code(code),
            Note("Vale 15 minutos e só pode ser usado uma vez. Nunca o partilhe: a equipa $brand nunca lho pede."),
            Note("Se não pediu isto, ignore este email: a sua palavra-passe não foi alterada."),
        ),
        footer = footer("Recebeu este email porque foi pedido um código para a sua conta."),
    )

    fun passwordChanged() = EmailContent(
        subject = "A sua palavra-passe foi alterada - $brand",
        title = "Palavra-passe *alterada*",
        preview = "Se não foi você, reponha-a já.",
        blocks = listOf(
            Paragraph("A palavra-passe da sua conta $brand foi alterada e todas as sessões foram terminadas. Se foi você, está tudo certo."),
            Paragraph("Se não foi você, crie já uma palavra-passe nova" + if (canReply) " e responda a este email." else "."),
            Button("Não fui eu", "$site/esqueci-palavra-passe"),
        ),
        footer = footer("Recebeu este email por segurança da sua conta."),
    )

    /** Confirmacao da compra + renuncia ao direito de livre resolucao em suporte duradouro (DL 24/2014). */
    fun purchase(paymentId: UUID, coins: Int, amountCents: Int, currency: String, waiverAt: Instant?) = EmailContent(
        subject = "Confirmação da compra - $brand",
        title = "Compra *confirmada*",
        preview = "$coins moedas já estão na sua conta.",
        blocks = listOf(
            Paragraph("Obrigado! As suas moedas já estão na conta, prontas a usar."),
            Details(
                listOf(
                    "Moedas" to "$coins",
                    "Preço (IVA incluído)" to price(amountCents, currency),
                    "Pedido" to "$paymentId",
                ),
            ),
            Button("Criar um vídeo", "$site/"),
            Note("As moedas não expiram. Os vídeos gerados ficam na sua biblioteca durante 90 dias."),
            Note(
                "Ao comprar, pediu expressamente que o fornecimento deste conteúdo digital começasse de imediato e reconheceu que, uma vez fornecido, " +
                    "perde o direito de livre resolução de 14 dias${waiverAt?.let { " (aceite em ${LISBON.format(it)}, hora de Lisboa)" } ?: ""}.",
            ),
            if (canReply) Note("Dúvidas? Responda a este email.") else Link("Dúvidas? Veja os contactos nos ", "Termos do serviço", "$site/termos"),
            Link("Também pode recorrer ao ", "Livro de Reclamações Eletrónico", "https://www.livroreclamacoes.pt"),
        ),
        footer = footer("Guarde este email: é a confirmação da sua compra."),
    )

    /** Mensagem de servico (nao e marketing): o pedido do utilizador ficou pronto. Sem imagem, sem anexo, so o link. */
    fun videoReady() = EmailContent(
        subject = "O seu vídeo está pronto - $brand",
        title = "O seu vídeo está *pronto*",
        preview = "Venha vê-lo e descarregá-lo.",
        blocks = listOf(
            Paragraph("O vídeo que pediu no $brand já está na sua biblioteca. É só abrir, ver e partilhar."),
            Button("Ver o meu vídeo", "$site/videos"),
            Note("Fica guardado durante 90 dias. Descarregue-o antes disso."),
            Link("Não quer receber este aviso? Desative-o em ", "Conta > Notificações", "$site/conta"),
        ),
        footer = footer("Recebeu este email porque pediu um vídeo."),
    )

    private fun footer(why: String) = if (canReply) why else "$why Este endereço não recebe respostas."

    private fun price(cents: Int, currency: String): String {
        val code = currency.trim().uppercase()
        return "%d,%02d %s".format(cents / 100, cents % 100, if (code == "EUR") "€" else code)
    }

    private companion object {
        val LISBON: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm").withZone(ZoneId.of("Europe/Lisbon"))
    }
}
