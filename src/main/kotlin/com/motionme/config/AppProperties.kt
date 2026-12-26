package com.motionme.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app")
data class AppProperties(
    val videoProvider: String,
    val publicUrl: String,
    val email: Email,
    val jwt: Jwt,
    val cors: Cors,
    val stripe: Stripe,
    val storage: Storage,
    val upload: Upload,
    val media: Media,
    val consent: Consent,
    val pricing: Pricing,
    val worker: Worker,
    val ops: Ops = Ops(),
    val preview: Preview = Preview(),
    val library: Library = Library(),
    val fal: Fal = Fal(),
    val watermark: Watermark = Watermark(),
    val magicHour: MagicHour = MagicHour(),
    val personPick: PersonPick = PersonPick(),
    /** Segredo partilhado com o BFF (Vercel) para assinar o IP do cliente. Vazio = confia so no remoteAddr. >= 32 chars. */
    val bffSharedSecret: String = "",
    /** Nome comercial mostrado em emails e nomes de ficheiro (APP_BRAND_NAME). Mudar a marca = mudar so esta variavel. */
    val brandName: String = "MotionMe",
) {
    /** Versao do nome segura para nomes de ficheiro: minusculas, so a-z0-9. */
    val brandSlug: String get() = brandName.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.ifEmpty { "video" }

    /** Endereco do site (APP_PUBLIC_URL) ja validado; null = por preencher. Ver [SiteAddress]. */
    val siteBase: String? get() = SiteAddress.base(publicUrl)
    /** Para onde o Stripe devolve quem paga: sempre o site atual. STRIPE_*_URL so contam se APP_PUBLIC_URL nao servir. */
    val checkoutSuccessUrl: String get() = siteBase?.let { "$it/?checkout=success" } ?: stripe.successUrl
    val checkoutCancelUrl: String get() = siteBase?.let { "$it/?checkout=cancel" } ?: stripe.cancelUrl
    /** Origens aceites pela API: o site atual e as que CORS_ALLOWED_ORIGINS acrescentar. */
    val corsOrigins: List<String> get() = (listOfNotNull(siteBase) + cors.allowedOrigins.map { it.trim() }.filter { it.isNotEmpty() }).distinct()

    /** replyTo (EMAIL_REPLY_TO): caixa que recebe as respostas dos clientes. Vazio = os emails nao pedem resposta. */
    data class Email(val provider: String, val resendApiKey: String, val from: String, val replyTo: String = "")
    data class Jwt(val secret: String, val ttlMinutes: Long, val refreshIdleDays: Long, val refreshMaxDays: Long)
    data class Cors(val allowedOrigins: List<String>)
    data class Stripe(val secretKey: String, val webhookSecret: String, val successUrl: String, val cancelUrl: String)
    data class Storage(
        val endpoint: String?,
        val region: String,
        val bucket: String,
        val accessKey: String,
        val secretKey: String,
        val pathStyle: Boolean,
        val autoCreateBucket: Boolean = false,
        /** Endereco do storage visto de FORA (browser/provedor), para links assinados. So dev local com Docker (endpoint interno != publico). */
        val publicEndpoint: String? = null,
    )
    /** retentionDays: fotos e videos de referencia enviados sao apagados do storage depois disto (minimizacao RGPD). */
    data class Upload(val maxPhotoBytes: Long, val maxVideoBytes: Long, val retentionDays: Long = 30, val maxPerDay: Int = 30, val maxStored: Int = 200)
    /** Adapter fal.ai (so usado com VIDEO_PROVIDER=fal). apiKey vem de FAL_KEY, nunca do codigo. */
    data class Fal(
        val apiKey: String = "",
        val model: String = "fal-ai/kling-video/v2.6/pro/motion-control",
        /** Qualidade "Normal": Kling Std, 720p. */
        val standardModel: String = "fal-ai/kling-video/v2.6/standard/motion-control",
        /** Troca de pessoa no video do trend (modo "No video do trend"). */
        val swapModel: String = "fal-ai/pixverse/swap",
        /**
         * Escolha da pessoa do video (CHARACTER_REPLACE): MiniMax H3 Max Recast. Teste real 20/12/2026 com a selfie do fundador:
         * cara muito proxima, 104 s, 21,56 unidades x 0,05 US$ = ~1,08 US$ para 5 s a 768P (~0,22 US$/s). Mantem o som do
         * video original (o endpoint nao tem interruptor de som).
         */
        val recastModel: String = "minimax/h3-max/recast",
        /** 768P (medido) ou 1080P (o guia da fal mostra ~0,58 US$/s: ~2,7x mais caro). */
        val recastResolution: String = "768P",
        val maxSubmitsPerHour: Int = 10,
        /** So muda nos testes (servidor local falso). O provider recusa tudo o que nao seja https ou 127.0.0.1: a chave segue neste destino. */
        val baseUrl: String = "https://queue.fal.run",
    )
    /**
     * Quem faz a "escolha de pessoa" (CHARACTER_REPLACE): FAL (H3 Max Recast, defeito: mesma conta e chave do resto),
     * MAGICHOUR (so se houver MAGICHOUR_API_KEY) ou OFF (interruptor de seguranca: desliga tudo, sem tocar no preco).
     */
    data class PersonPick(val engine: Engine = Engine.FAL) {
        enum class Engine { FAL, MAGICHOUR, OFF }
    }
    /**
     * Marca "MotionMe" queimada no video (WATERMARK_MODE). PREVIEW = so na previa gratis, o video pago sai limpo
     * (pedido do fundador, 25/12/2026, ADR-053); ALL = em todos; OFF = em nenhum.
     * Mudar so afeta jobs NOVOS: a decisao fica gravada no job.
     */
    data class Watermark(val mode: Mode = Mode.PREVIEW) {
        enum class Mode { ALL, PREVIEW, OFF }
    }
    /**
     * Magic Hour (MAGICHOUR_API_KEY): "Character Replace", a troca da pessoa ESCOLHIDA no video do trend.
     * Chave vazia = o adapter nem existe e a escolha de pessoa fica desligada. Cada pedido GASTA creditos pagos.
     * NAO VERIFICADO contra a API real (sem chave ate agora): confirmar no teste de fumo, com teto, antes de ativar o preco.
     */
    data class MagicHour(
        val apiKey: String = "",
        /** minimax-h3: o modelo testado a mao (20/12/2026). Aceita escolha da pessoa por ponto no modo "replace". */
        val model: String = "minimax-h3",
        val resolution: String = "720p",
        val baseUrl: String = "https://api.magichour.ai",
        /** Hosts de onde aceitamos o link do resultado (anti-SSRF). So host de CDN; confirmado no 1.o teste real. */
        val resultHosts: List<String> = listOf("d28dkohlqf5vwj.cloudfront.net"),
    )
    data class Media(val ffmpegPath: String, val ffmpegRequired: Boolean, val timeoutSeconds: Long)
    data class Consent(val currentVersion: String)
    /** Margem sobre a receita LIQUIDA (sem IVA e sem taxa do gateway) vs custo do provedor. Valores em cêntimos de EUR. */
    data class Pricing(
        val minMargin: Double,
        val vatRate: Double = 0.23,
        val gatewayFeePct: Double = 0.029,
        val gatewayFeeFixedCents: Int = 25,
        val maxVideoSeconds: Int = 10,
    )
    data class Preview(
        /** Desligada por defeito: a previa gratis gasta dinheiro no provedor, ligar e decisao humana. */
        val enabled: Boolean = false,
        /** Teto diario global do custo estimado das previas (centimos). */
        val dailyCapCents: Long = 500,
        val maxPerIpPerDay: Int = 2,
    )
    data class Ops(
        /** Destino dos alertas operacionais. Vazio = so log. */
        val alertEmail: String = "",
        /** Alerta quando o custo estimado no provedor, hoje, passa este valor (centimos). */
        val dailySpendAlertCents: Long = 3000,
        /**
         * Segredo servidor-a-servidor do Ops Console (OPS_API_SECRET, >= 32 caracteres). Vazio ou curto = /api/v1/ops fechado.
         * So o servidor do Ops o conhece; nunca chega ao browser.
         */
        val apiSecret: String = "",
        /** Avisos de saldo no fal (US$): "a acabar" e "critico". */
        val falBalanceWarnUsd: Double = 10.0,
        val falBalanceCriticalUsd: Double = 5.0,
        /** Cambio usado SO para estimar quantos videos cabem no saldo (o mesmo das V35/V36). */
        val usdToEur: Double = 0.955,
        /** API de faturacao do fal. So muda nos testes: a chave segue neste destino (https ou 127.0.0.1). */
        val falBillingUrl: String = "https://api.fal.ai/v1",
        /** Avisos no telemovel. Vazios = desligado (fica so no painel e no log). */
        val telegramBotToken: String = "",
        val telegramChatId: String = "",
        val telegramUrl: String = "https://api.telegram.org",
        val backupKeepDays: Int = 30,
        val requestLogDays: Int = 30,
    )
    data class Worker(val pollIntervalMs: Long, val pendingTimeoutSeconds: Long, val processingTimeoutSeconds: Long = 1800)
    /** Quantos dias o video pronto fica na biblioteca (ADR-017). Limite 1..365 validado no uso. */
    data class Library(
        val retentionDays: Long = 90,
        /** Hosts (e sub-dominios) de onde aceitamos copiar o resultado. Anti-SSRF: o URL vem do provedor. */
        val archiveHosts: List<String> = listOf("fal.media", "fal.run", "d28dkohlqf5vwj.cloudfront.net"),
        val maxResultBytes: Long = 150L * 1024 * 1024,
        val maxArchiveAttempts: Int = 8,
    )
}
