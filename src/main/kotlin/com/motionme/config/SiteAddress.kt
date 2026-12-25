package com.motionme.config

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.net.URI

/**
 * O endereco do site e o nome da marca escrevem-se UMA vez (APP_PUBLIC_URL e APP_BRAND_NAME); tudo o resto sai daqui:
 * o regresso do pagamento, a origem aceite pela API e o remetente dos emails. Antes o dominio vivia em 5 variaveis, e
 * esquecer uma na troca de dominio mandava quem pagou para o site antigo.
 */
object SiteAddress {
    /** Endereco utilizavel, sem barra final, ou null: exige https e um dominio real (http so em localhost). */
    fun base(publicUrl: String): String? {
        val uri = runCatching { URI(publicUrl.trim().trimEnd('/')) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        val local = host == "localhost" || host == "127.0.0.1"
        val okScheme = uri.scheme == "https" || (uri.scheme == "http" && local)
        if (!okScheme || (!local && !host.contains('.')) || uri.userInfo != null || uri.query != null || uri.fragment != null) return null
        if (!uri.path.isNullOrEmpty()) return null
        return "${uri.scheme}://$host" + if (uri.port > 0) ":${uri.port}" else ""
    }

    /**
     * Remetente dos emails quando EMAIL_FROM nao esta preenchido: "Marca <no-reply@dominio>".
     * null enquanto o site viver num endereco emprestado (vercel.app, localhost): dai ninguem pode enviar email.
     */
    fun sender(publicUrl: String, brandName: String): String? {
        val host = base(publicUrl)?.let { URI(it).host.removePrefix("www.") } ?: return null
        if (!host.contains('.') || host == "127.0.0.1" || host.endsWith(".vercel.app")) return null
        val name = brandName.filterNot { it in "<>\"@,;:\\" || it.isISOControl() }.trim().ifEmpty { host }
        return "$name <no-reply@$host>"
    }
}

/** Diz no arranque que endereco e que nome estao a valer: numa troca de dominio confirma-se aqui, sem adivinhar. */
@Component
class SiteAddressCheck(props: AppProperties) {
    init {
        val log = LoggerFactory.getLogger(javaClass)
        if (props.siteBase == null) {
            check(props.checkoutSuccessUrl.isNotBlank() && props.checkoutCancelUrl.isNotBlank()) {
                "APP_PUBLIC_URL must be the public address of the site (https://domain)"
            }
            log.error("event=site_address_invalid APP_PUBLIC_URL must be 'https://domain': e-mail links are broken")
        }
        log.info("event=site_address brand=\"{}\" site={} checkout_return={}", props.brandName, props.siteBase, props.checkoutSuccessUrl)
    }
}
