package com.motionme.email

import org.springframework.web.util.HtmlUtils

/** Um email escreve-se UMA vez, em blocos. Daqui saem as duas versoes (HTML e texto), que assim nunca dizem coisas diferentes. */
data class EmailContent(
    val subject: String,
    /** Titulo grande. A palavra entre *asteriscos* sai com o destaque da marca (igual aos titulos do site). */
    val title: String,
    /** Frase que a caixa de entrada mostra ao lado do assunto. */
    val preview: String,
    val blocks: List<EmailBlock>,
    /** Fecho em letra pequena: porque recebeu isto e se pode responder. */
    val footer: String,
)

sealed interface EmailBlock {
    data class Paragraph(val text: String) : EmailBlock
    /** [showUrl]: escreve tambem o endereco, para quem tem um programa de email que nao abre o botao. */
    data class Button(val label: String, val url: String, val showUrl: Boolean = false) : EmailBlock
    data class Code(val value: String) : EmailBlock
    data class Details(val rows: List<Pair<String, String>>) : EmailBlock
    data class Note(val text: String) : EmailBlock
    data class Link(val before: String, val label: String, val url: String) : EmailBlock
}

/**
 * Desenho dos emails: a paleta do site, tabelas e estilos em linha (o Outlook ignora o resto).
 * Sem imagens de proposito: o Outlook e o Gmail bloqueiam-nas em remetentes novos e o email ficava com buracos.
 */
class EmailTemplate(private val brandName: String, private val siteUrl: String) {

    fun text(c: EmailContent): String = buildString {
        append(c.title.replace("*", "")).append("\n\n")
        c.blocks.forEach { b ->
            when (b) {
                is EmailBlock.Paragraph -> append(b.text)
                is EmailBlock.Button -> append(b.label).append(":\n").append(b.url)
                is EmailBlock.Code -> append(b.value)
                is EmailBlock.Details -> append(b.rows.joinToString("\n") { (k, v) -> "- $k: $v" })
                is EmailBlock.Note -> append(b.text)
                is EmailBlock.Link -> append(b.before).append(b.label).append(": ").append(b.url)
            }
            append("\n\n")
        }
        append("--\n").append(brandName).append(" - ").append(siteUrl).append('\n').append(c.footer)
    }

    fun html(c: EmailContent): String {
        val title = esc(c.title).replace(EMPHASIS, "<em style=\"font-family:Georgia,'Times New Roman',serif;font-style:italic;font-weight:400;color:#FFC95C\">$1</em>")
        return """<!doctype html>
<html lang="pt-PT" dir="ltr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="color-scheme" content="light dark">
<meta name="supported-color-schemes" content="light dark">
<title>${esc(c.subject)}</title>
<style>
@media (max-width:600px){.pad{padding-left:24px!important;padding-right:24px!important}.h1{font-size:28px!important}.btn a{display:block!important}.btn{width:100%!important}}
@media (prefers-color-scheme:dark){.bg{background:#0C0B10!important}.card{background:#1D1B27!important}.tx{color:#F4F3F8!important}.tx2{color:#A9A5BF!important}.box{background:#15141C!important;border-color:#2A2838!important}.ln{border-color:#2A2838!important}.lk{color:#C4B5FF!important}}
</style>
</head>
<body class="bg" style="margin:0;padding:0;background:#EFEDF6">
<div lang="pt-PT" dir="ltr" style="display:none;max-height:0;overflow:hidden;opacity:0">${esc(c.preview)}${"&#847;&zwnj;&nbsp;".repeat(60)}</div>
<table lang="pt-PT" dir="ltr" role="presentation" class="bg" width="100%" cellpadding="0" cellspacing="0" border="0" style="background:#EFEDF6">
<tr><td align="center" style="padding:32px 12px">
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="max-width:560px;font-family:$SANS">
<tr><td bgcolor="#7C5CFF" style="height:6px;line-height:6px;font-size:0;background:#7C5CFF;background-image:linear-gradient(90deg,#7C5CFF,#FF4FA3 55%,#FFB020);border-radius:20px 20px 0 0">&nbsp;</td></tr>
<tr><td class="pad" bgcolor="#0C0B10" style="background:#0C0B10;padding:28px 40px 36px">
<table role="presentation" cellpadding="0" cellspacing="0" border="0"><tr>
<td width="24" height="24" bgcolor="#7C5CFF" style="width:24px;height:24px;background:#7C5CFF;background-image:linear-gradient(135deg,#7C5CFF,#FF4FA3);border-radius:8px;font-size:0;line-height:0">&nbsp;</td>
<td style="padding-left:10px;font-family:$SANS;font-size:20px;line-height:24px;font-weight:800;letter-spacing:-.5px"><a href="${esc(siteUrl)}" style="color:#F4F3F8;text-decoration:none">${esc(brandName)}</a></td>
</tr></table>
<h1 class="h1" style="margin:32px 0 0;font-family:$SANS;font-size:34px;line-height:1.15;font-weight:700;letter-spacing:-.6px;color:#F4F3F8">$title</h1>
</td></tr>
<tr><td class="card pad" bgcolor="#FFFFFF" style="background:#FFFFFF;border-radius:0 0 20px 20px;padding:32px 40px 16px">
${c.blocks.joinToString("\n") { block(it) }}
</td></tr>
<tr><td class="pad tx2" align="center" style="padding:24px 40px 0;font-family:$SANS;font-size:13px;line-height:1.6;color:#5D5875">
<a class="lk" href="${esc(siteUrl)}" style="color:#5B3BD9;font-weight:700;text-decoration:none">${esc(siteUrl.substringAfter("://"))}</a><br>${esc(c.footer)}
</td></tr>
</table>
</td></tr>
</table>
</body>
</html>"""
    }

    private fun block(b: EmailBlock): String = when (b) {
        is EmailBlock.Paragraph -> """<p class="tx" style="margin:0 0 20px;font-size:17px;line-height:1.6;color:#1D1B27">${esc(b.text)}</p>"""
        is EmailBlock.Note -> """<p class="tx2" style="margin:0 0 16px;font-size:14px;line-height:1.6;color:#5D5875">${esc(b.text)}</p>"""
        is EmailBlock.Link -> """<p class="tx2" style="margin:0 0 16px;font-size:14px;line-height:1.6;color:#5D5875">${esc(b.before)}<a class="lk" href="${esc(b.url)}" style="color:#5B3BD9;font-weight:600">${esc(b.label)}</a></p>"""
        is EmailBlock.Code -> """<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="margin:0 0 24px"><tr><td class="box tx" align="center" bgcolor="#F6F4FF" style="background:#F6F4FF;border:1px solid #E0D8FF;border-radius:16px;padding:22px 8px;font-family:Consolas,Menlo,'Courier New',monospace;font-size:38px;line-height:1;font-weight:700;letter-spacing:10px;color:#1D1B27">${esc(b.value)}</td></tr></table>"""
        is EmailBlock.Details -> b.rows.joinToString("", """<table class="box" width="100%" cellpadding="0" cellspacing="0" border="0" style="margin:0 0 24px;background:#F9F8FC;border:1px solid #E9E7F1;border-radius:16px;border-collapse:separate">""", "</table>") { (k, v) ->
            """<tr><th class="tx2" scope="row" align="left" valign="top" style="padding:12px 8px 12px 18px;font-size:14px;line-height:1.5;font-weight:400;color:#5D5875;white-space:nowrap">${esc(k)}</th><td class="tx" align="right" style="padding:12px 18px 12px 8px;font-size:15px;line-height:1.5;font-weight:700;color:#1D1B27;word-break:break-word">${esc(v)}</td></tr>"""
        }
        is EmailBlock.Button -> {
            val copy = if (!b.showUrl) "" else """<p class="tx2" style="margin:0 0 20px;font-size:13px;line-height:1.6;color:#5D5875">Se o botão não abrir, copie este endereço para o browser:<br><span style="word-break:break-all">${esc(b.url)}</span></p>"""
            """<table role="presentation" class="btn" cellpadding="0" cellspacing="0" border="0" style="margin:4px 0 28px"><tr><td align="center" bgcolor="#FFB020" style="background:#FFB020;border-radius:14px"><a href="${esc(b.url)}" style="display:inline-block;padding:16px 32px;font-family:$SANS;font-size:17px;line-height:20px;font-weight:700;color:#1A1200;text-decoration:none">${esc(b.label)}</a></td></tr></table>$copy"""
        }
    }

    private companion object {
        const val SANS = "'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,Helvetica,Arial,sans-serif"
        val EMPHASIS = Regex("\\*([^*]+)\\*")
        fun esc(s: String): String = HtmlUtils.htmlEscape(s, "UTF-8")
    }
}
