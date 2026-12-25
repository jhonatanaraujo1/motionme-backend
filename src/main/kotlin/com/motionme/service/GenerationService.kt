package com.motionme.service

import com.motionme.config.AppProperties
import com.motionme.domain.AssetKind
import com.motionme.domain.JobStatus
import com.motionme.domain.JobType
import com.motionme.domain.LedgerKind
import com.motionme.exception.BadRequestException
import com.motionme.exception.NotFoundException
import com.motionme.provider.PersonReplacement
import com.motionme.provider.ProviderRequest
import com.motionme.provider.VideoProvider
import com.motionme.storage.ObjectStorage
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import java.sql.ResultSet
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** Uma pessoa do video do trend e a foto do cliente que fica no lugar dela. */
data class PersonPhoto(val personId: UUID, val photoAssetId: UUID)

data class CreateJob(
    val type: JobType,
    val photoAssetId: UUID,
    val referenceVideoAssetId: UUID?,
    val templateId: UUID?,
    val sceneryPrompt: String?,
    val script: String?,
    /** Qual pessoa do video do trend passa a ser o cliente (so CHARACTER_REPLACE). Par 1: leva a foto [photoAssetId]. */
    val targetPersonId: UUID? = null,
    /** As OUTRAS pessoas do mesmo video, cada uma com a sua foto (so CHARACTER_REPLACE). Quem nao aparece fica como no original. */
    val morePeople: List<PersonPhoto> = emptyList(),
)

data class JobView(
    val id: UUID,
    val type: JobType,
    val status: JobStatus,
    val photoAssetId: UUID,
    val templateId: UUID?,
    val coinsCharged: Int,
    val resultUrl: String?,
    val failureReason: String?,
    val createdAt: Instant,
    /** Quando o video sai da biblioteca (ADR-017). Null enquanto nao ficou pronto. */
    val expiresAt: Instant?,
    /** true quando o prazo passou: o link nao e mais devolvido. */
    val expired: Boolean,
    /**
     * true = o provedor ja acabou mas a copia COM marca de agua ainda nao esta pronta (segundos): nao ha link ainda,
     * e nao e "expirado". O link limpo do provedor nunca e entregue neste intervalo.
     */
    val finalizing: Boolean = false,
)

@Service
class GenerationService(
    private val jdbc: JdbcClient,
    private val tx: TransactionTemplate,
    private val ledger: LedgerService,
    private val pricing: PricingService,
    private val consent: ConsentService,
    private val storage: ObjectStorage,
    private val provider: VideoProvider,
    private val templates: TemplateService,
    private val personPick: PersonPickGate,
    private val guard: AccountGuard,
    private val props: AppProperties,
    private val rateLimits: com.motionme.security.RateLimitStore,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun create(userId: UUID, req: CreateJob): JobView {
        guard.requireNotBlocked(userId)
        consent.requireAccepted(userId)

        val script = req.script?.trim()?.takeIf { it.isNotEmpty() }
        val scenery = req.sceneryPrompt?.trim()?.takeIf { it.isNotEmpty() }
        when (req.type) {
            JobType.MOTION_TRANSFER_SCRIPT -> if (script == null) throw BadRequestException("script is required for ${req.type}")
            JobType.MOTION_TRANSFER, JobType.MOTION_TRANSFER_STD -> if (script != null) throw BadRequestException("script is only allowed for MOTION_TRANSFER_SCRIPT")
            JobType.PERSON_SWAP -> {
                if (script != null) throw BadRequestException("script is not allowed for PERSON_SWAP")
                // A troca mantem o cenario do video original: pedir outro cenario seria cobrar algo que nao se aplica.
                if (scenery != null) throw BadRequestException("scenery is not allowed for PERSON_SWAP")
            }
            JobType.CHARACTER_REPLACE -> {
                if (script != null) throw BadRequestException("script is not allowed for CHARACTER_REPLACE")
                if (scenery != null) throw BadRequestException("scenery is not allowed for CHARACTER_REPLACE")
                if (req.templateId == null || req.targetPersonId == null) throw BadRequestException("CHARACTER_REPLACE needs a trend and the person to replace")
                // Sem fornecedor capaz ou sem preco ativo a escolha de pessoa nao existe (nada e debitado).
                if (!personPick.enabled()) throw BadRequestException("Choosing the person is not available right now", "PERSON_PICK_NOT_AVAILABLE")
            }
        }
        if (req.type != JobType.CHARACTER_REPLACE && (req.targetPersonId != null || req.morePeople.isNotEmpty())) {
            throw BadRequestException("targetPersonId and morePeople are only allowed for CHARACTER_REPLACE")
        }
        // Exatamente UMA fonte de movimento: template do catalogo (fluxo principal) OU video proprio do usuario.
        if ((req.templateId == null) == (req.referenceVideoAssetId == null)) {
            throw BadRequestException("Provide exactly one of templateId or referenceVideoAssetId")
        }
        val photoKey = assetKey(userId, req.photoAssetId, AssetKind.PHOTO)
        if (req.type == JobType.PERSON_SWAP && req.templateId != null && !templates.supportsSwap(req.templateId)) {
            throw BadRequestException("This trend does not support swapping the person", "SWAP_NOT_SUPPORTED")
        }
        val template = req.templateId?.let { templates.requireActive(it) }
        // Os trends longos tem linha de preco propria (V40): desligada = nao se vende, nada e debitado.
        if (req.type == JobType.CHARACTER_REPLACE && PersonPickPrice.line(template?.durationSeconds) !in personPick.activePrices()) {
            throw BadRequestException("Choosing the person is not available right now", "PERSON_PICK_NOT_AVAILABLE")
        }
        val videoKey = template?.referenceStorageKey ?: assetKey(userId, req.referenceVideoAssetId!!, AssetKind.REFERENCE_VIDEO)
        // Pessoas escolhidas, cada uma com a sua foto: tem de ser DESTE trend e de fotos DESTE utilizador (pedido invalido =
        // nada e debitado). Ficam por ordem da posicao no video (esquerda -> direita), que e a ordem das fotos ao fornecedor.
        val pairs = if (req.type == JobType.CHARACTER_REPLACE) listOf(PersonPhoto(req.targetPersonId!!, req.photoAssetId)) + req.morePeople else emptyList()
        if (pairs.map { it.personId }.toSet().size != pairs.size) throw BadRequestException("Each person can only be replaced once", "PERSON_DUPLICATED")
        if (pairs.size > provider.maxPersonReplacements) throw BadRequestException("Too many people for this video", "TOO_MANY_PEOPLE")
        val chosen = pairs.map { pp ->
            val t = templates.target(req.templateId!!, pp.personId) ?: throw BadRequestException("Unknown person for this trend", "PERSON_NOT_FOUND")
            Triple(pp, t, assetKey(userId, pp.photoAssetId, AssetKind.PHOTO))
        }.sortedBy { it.second.position }
        val target = chosen.firstOrNull { it.first.personId == req.targetPersonId }?.second
        // Som: so o de um template curado e aprovado (producao propria). O video de referencia do utilizador nunca o mantem.
        val keepSound = template?.keepsOriginalSound == true
        val quote = pricing.quote(req.type, scenery != null, template?.durationSeconds)
        // Marca de agua: decidida AGORA e gravada no job (mudar a politica depois so afeta jobs novos).
        val watermark = props.watermark.mode == AppProperties.Watermark.Mode.ALL

        // Debito + job na MESMA transacao: nunca existe job sem cobranca nem cobranca sem job.
        val jobId = UUID.randomUUID()
        tx.executeWithoutResult {
            ledger.debit(userId, quote.totalCoins.toLong(), "job:$jobId:debit", "JOB", jobId.toString())
            jdbc.sql(
                """INSERT INTO generation_jobs
                   (id, user_id, job_type, photo_asset_id, reference_video_asset_id, template_id, scenery_prompt, script, coins_charged, watermark, target_person_id)
                   VALUES (:id, :u, :t, :p, :v, :tpl, :s, :sc, :c, :wm, :tp)""",
            ).param("id", jobId).param("u", userId).param("t", req.type.name).param("p", req.photoAssetId)
                .param("v", req.referenceVideoAssetId).param("tpl", req.templateId).param("s", scenery).param("sc", script)
                .param("c", quote.totalCoins).param("wm", watermark).param("tp", req.targetPersonId).update()
            chosen.forEach { (pp, _, _) ->
                jdbc.sql("INSERT INTO job_person_photos (job_id, person_id, photo_asset_id) VALUES (:j, :p, :a)")
                    .param("j", jobId).param("p", pp.personId).param("a", pp.photoAssetId).update()
            }
        }

        // Chamada externa FORA da transacao. Falhou => estorna. Crash aqui => JobWorker estorna por timeout.
        try {
            val ttl = Duration.ofHours(1)
            val providerJobId = provider.submit(
                ProviderRequest(
                    jobId, req.type, storage.presignGet(photoKey, ttl), storage.presignGet(videoKey, ttl), scenery, script, keepSound,
                    target = target, durationSeconds = template?.durationSeconds,
                    replacements = chosen.map { (_, t, key) -> PersonReplacement(storage.presignGet(key, ttl), t) },
                    peopleInTrend = if (chosen.isEmpty()) null else templates.peopleCount(req.templateId!!),
                ),
            )
            jdbc.sql(
                "UPDATE generation_jobs SET status = 'PROCESSING', provider = :p, provider_job_id = :pj, updated_at = now() WHERE id = :id AND status = 'PENDING'",
            ).param("p", provider.name).param("pj", providerJobId).param("id", jobId).update()
        } catch (e: Exception) {
            log.error("Provider submit failed for job {}: {}", jobId, e.message)
            failAndRefund(jobId, "Provider rejected or was unavailable")
        }
        return get(userId, jobId)
    }

    /**
     * Previa gratis (conversao): 1 por utilizador, so em trends com troca de pessoa (modelo mais barato), sem tocar no ledger.
     * O prejuizo maximo e o teto diario global (app.preview.daily-cap-cents), medido e reservado sob lock: nao depende de
     * quantas contas sejam criadas. Desligada por defeito (app.preview.enabled): gastar dinheiro e decisao humana.
     * Mensagens genericas de proposito: nao revelam qual regra de abuso disparou.
     */
    fun createPreview(userId: UUID, clientIp: String, photoAssetId: UUID, templateId: UUID): JobView {
        val unavailable = BadRequestException("Free preview is not available right now", "PREVIEW_NOT_AVAILABLE")
        if (!props.preview.enabled) throw unavailable
        guard.requireNotBlocked(userId)
        consent.requireAccepted(userId)
        val email = jdbc.sql("SELECT email FROM users WHERE id = :id AND deleted_at IS NULL").param("id", userId)
            .query { rs, _ -> rs.getString(1) }.optional().orElseThrow { NotFoundException("User not found") }
        if (DisposableEmails.isDisposable(email)) throw unavailable
        if (!templates.supportsSwap(templateId)) throw unavailable
        if (rateLimits.hit("preview:ip:$clientIp", 86_400) > props.preview.maxPerIpPerDay) throw unavailable

        val photoKey = assetKey(userId, photoAssetId, AssetKind.PHOTO)
        val template = templates.requireActive(templateId)
        val videoKey = template.referenceStorageKey
        val cost = jdbc.sql("SELECT est_provider_cost_cents FROM job_prices WHERE job_type = 'PERSON_SWAP'")
            .query { rs, _ -> rs.getLong(1) }.optional().orElseThrow { unavailable }

        val jobId = UUID.randomUUID()
        tx.executeWithoutResult {
            // Serializa a reserva do orcamento entre replicas: dois pedidos simultaneos nunca ultrapassam o teto.
            jdbc.sql("SELECT pg_advisory_xact_lock(hashtext('preview_budget'))").query().listOfRows()
            val spent = jdbc.sql(
                "SELECT coalesce(sum(p.est_provider_cost_cents), 0) FROM generation_jobs j JOIN job_prices p ON p.job_type = j.job_type " +
                    "WHERE j.is_preview AND j.status <> 'FAILED' AND j.created_at >= date_trunc('day', now())",
            ).query { rs, _ -> rs.getLong(1) }.single()
            if (spent + cost > props.preview.dailyCapCents) throw BadRequestException("Free previews are over for today, try tomorrow", "PREVIEW_CAP_REACHED")
            val claimed = jdbc.sql("UPDATE users SET preview_used_at = now() WHERE id = :id AND preview_used_at IS NULL")
                .param("id", userId).update()
            if (claimed == 0) throw BadRequestException("You already used your free preview", "PREVIEW_ALREADY_USED")
            jdbc.sql(
                """INSERT INTO generation_jobs (id, user_id, job_type, photo_asset_id, template_id, coins_charged, is_preview, watermark)
                   VALUES (:id, :u, 'PERSON_SWAP', :p, :tpl, 0, true, :wm)""",
                // A previa gratis leva SEMPRE a marca (e o que a distingue do video pago), salvo com a marca desligada.
            ).param("id", jobId).param("u", userId).param("p", photoAssetId).param("tpl", templateId)
                .param("wm", props.watermark.mode != AppProperties.Watermark.Mode.OFF).update()
        }
        try {
            val ttl = Duration.ofHours(1)
            val providerJobId = provider.submit(
                ProviderRequest(jobId, JobType.PERSON_SWAP, storage.presignGet(photoKey, ttl), storage.presignGet(videoKey, ttl), null, null, template.keepsOriginalSound),
            )
            jdbc.sql("UPDATE generation_jobs SET status = 'PROCESSING', provider = :p, provider_job_id = :pj, updated_at = now() WHERE id = :id AND status = 'PENDING'")
                .param("p", provider.name).param("pj", providerJobId).param("id", jobId).update()
        } catch (e: Exception) {
            log.error("Provider submit failed for preview job {}: {}", jobId, e.message)
            failAndRefund(jobId, "Provider rejected or was unavailable")
        }
        return get(userId, jobId)
    }

    /** O ecra so oferece a previa a quem a pode usar agora (ligada, ainda nao usada, nao descartavel, dentro do teto). */
    fun previewAvailable(userId: UUID): Boolean {
        if (!props.preview.enabled) return false
        val row = jdbc.sql("SELECT email, preview_used_at IS NULL FROM users WHERE id = :id AND deleted_at IS NULL AND blocked_at IS NULL")
            .param("id", userId).query { rs, _ -> rs.getString(1) to rs.getBoolean(2) }.optional().orElse(null) ?: return false
        if (!row.second || DisposableEmails.isDisposable(row.first)) return false
        val cost = jdbc.sql("SELECT est_provider_cost_cents FROM job_prices WHERE job_type = 'PERSON_SWAP'")
            .query { rs, _ -> rs.getLong(1) }.optional().orElse(null) ?: return false
        val spent = jdbc.sql(
            "SELECT coalesce(sum(p.est_provider_cost_cents), 0) FROM generation_jobs j JOIN job_prices p ON p.job_type = j.job_type " +
                "WHERE j.is_preview AND j.status <> 'FAILED' AND j.created_at >= date_trunc('day', now())",
        ).query { rs, _ -> rs.getLong(1) }.single()
        return spent + cost <= props.preview.dailyCapCents
    }

    fun get(userId: UUID, jobId: UUID): JobView =
        jdbc.sql("SELECT * FROM generation_jobs WHERE id = :id AND user_id = :u").param("id", jobId).param("u", userId)
            .query { rs, _ -> view(rs) }.optional().orElseThrow { NotFoundException("Job not found") }

    fun list(userId: UUID, limit: Int): List<JobView> =
        jdbc.sql("SELECT * FROM generation_jobs WHERE user_id = :u AND purged_at IS NULL AND (expires_at IS NULL OR expires_at > now()) ORDER BY created_at DESC LIMIT :l")
            .param("u", userId).param("l", limit.coerceIn(1, 100)).query { rs, _ -> view(rs) }.list()

    /** Marca FAILED e devolve as moedas. Idempotente (lock da linha + chave de ledger fixa). */
    fun failAndRefund(jobId: UUID, reason: String) {
        tx.executeWithoutResult {
            val row = jdbc.sql("SELECT user_id, status, coins_charged FROM generation_jobs WHERE id = :id FOR UPDATE")
                .param("id", jobId)
                .query { rs, _ -> Triple(rs.getObject(1, UUID::class.java), rs.getString(2), rs.getInt(3)) }
                .optional().orElse(null) ?: return@executeWithoutResult
            if (row.second == "FAILED" || row.second == "SUCCEEDED") return@executeWithoutResult
            jdbc.sql("UPDATE generation_jobs SET status = 'FAILED', failure_reason = :r, updated_at = now() WHERE id = :id")
                .param("r", reason.take(300)).param("id", jobId).update()
            if (row.third > 0) ledger.credit(row.first, LedgerKind.REFUND, row.third.toLong(), "job:$jobId:refund", "JOB", jobId.toString())
            // Previa gratis que falhou do nosso lado (ou do provedor): devolve o direito, sem ledger (nunca houve cobranca).
            else jdbc.sql("UPDATE users SET preview_used_at = NULL WHERE id = :u").param("u", row.first).update()
        }
    }

    fun markSucceeded(jobId: UUID, resultUrl: String) {
        // O link vem do provedor e e exibido ao usuario: so https (nunca javascript:, data:, http:) e tamanho sano.
        if (!resultUrl.startsWith("https://") || resultUrl.length > 1000 || resultUrl.any { it.isWhitespace() || it.isISOControl() }) {
            log.error("Provider returned an invalid result URL for job {}", jobId)
            failAndRefund(jobId, "Provider returned an invalid result")
            return
        }
        jdbc.sql(
            "UPDATE generation_jobs SET status = 'SUCCEEDED', result_url = :r, updated_at = now(), " +
                "expires_at = now() + make_interval(days => :d) WHERE id = :id AND status IN ('PENDING','PROCESSING')",
        ).param("r", resultUrl.take(1000)).param("d", props.library.retentionDays.coerceIn(1, 365).toInt()).param("id", jobId).update()
    }

    private fun assetKey(userId: UUID, assetId: UUID, kind: AssetKind): String =
        jdbc.sql("SELECT storage_key FROM assets WHERE id = :id AND user_id = :u AND kind = :k AND purged_at IS NULL")
            .param("id", assetId).param("u", userId).param("k", kind.name)
            .query { rs, _ -> rs.getString(1) }.optional()
            .orElseThrow { NotFoundException("Asset $assetId ($kind) not found") }

    private fun view(rs: ResultSet): JobView {
        val expiresAt = rs.getTimestamp("expires_at")?.toInstant()
        val expired = rs.getTimestamp("purged_at") != null || (expiresAt != null && !expiresAt.isAfter(Instant.now()))
        return buildView(rs, expiresAt, expired)
    }

    private fun buildView(rs: ResultSet, expiresAt: Instant?, expired: Boolean): JobView {
        // Pronto no provedor mas a copia com marca ainda nao existe: sem link (o limpo nao se entrega). Se o arquivo esgotar as
        // tentativas, entrega o link do provedor: pagar e nao receber o video e pior do que receber sem marca.
        val finalizing = !expired && rs.getString("status") == "SUCCEEDED" && rs.getBoolean("watermark") &&
            rs.getString("result_key") == null && rs.getInt("archive_attempts") < props.library.maxArchiveAttempts
        return buildView(rs, expiresAt, expired, finalizing)
    }

    private fun buildView(rs: ResultSet, expiresAt: Instant?, expired: Boolean, finalizing: Boolean) = JobView(
        id = rs.getObject("id", UUID::class.java),
        type = JobType.valueOf(rs.getString("job_type")),
        status = JobStatus.valueOf(rs.getString("status")),
        photoAssetId = rs.getObject("photo_asset_id", UUID::class.java),
        templateId = rs.getObject("template_id", UUID::class.java),
        coinsCharged = rs.getInt("coins_charged"),
        finalizing = finalizing,
        resultUrl = if (expired || finalizing) null else rs.getString("result_key")?.let { key ->
            // Copia nossa: link assinado de curta duracao (o ecra renova ao recarregar). Falha ao assinar cai no link original.
            runCatching { storage.presignGet(key, Duration.ofHours(2)) }.getOrNull()
        } ?: if (expired) null else rs.getString("result_url"),
        failureReason = rs.getString("failure_reason"),
        createdAt = rs.getTimestamp("created_at").toInstant(),
        expiresAt = expiresAt,
        expired = expired,
    )
}
