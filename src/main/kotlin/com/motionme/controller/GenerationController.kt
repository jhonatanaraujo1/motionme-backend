package com.motionme.controller

import com.motionme.dto.CreateGenerationRequest
import com.motionme.dto.CreatePreviewRequest
import com.motionme.service.CreateJob
import com.motionme.service.ExportService
import com.motionme.service.ExportView
import com.motionme.service.GenerationService
import com.motionme.service.JobView
import com.motionme.service.PriceLine
import com.motionme.service.PricingService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class PriceResponse(val jobType: String, val coins: Int)

@RestController
@RequestMapping("/api/v1")
class GenerationController(
    private val generation: GenerationService,
    private val pricing: PricingService,
    private val exports: ExportService,
    private val clientIp: com.motionme.security.ClientIp,
) {
    /** Nao expõe custo do provedor, so o preco em moedas. */
    @GetMapping("/pricing")
    fun pricing(): List<PriceResponse> = pricing.lines().map { PriceResponse(it.jobType, it.coins) }

    @PostMapping("/generations")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun create(@AuthenticationPrincipal userId: UUID, @Valid @RequestBody req: CreateGenerationRequest): JobView =
        generation.create(
            userId,
            CreateJob(
                req.type!!, req.photoAssetId!!, req.referenceVideoAssetId, req.templateId, req.sceneryPrompt, req.script, req.targetPersonId,
                req.morePeople.orEmpty().map { com.motionme.service.PersonPhoto(it.personId!!, it.photoAssetId!!) },
            ),
        )

    /** Previa gratis (1 por conta, teto diario global). Desligada por defeito; ver app.preview. */
    @PostMapping("/generations/preview")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun preview(@AuthenticationPrincipal userId: UUID, @Valid @RequestBody req: CreatePreviewRequest, http: jakarta.servlet.http.HttpServletRequest): JobView =
        generation.createPreview(userId, clientIp.of(http), req.photoAssetId!!, req.templateId!!)

    @GetMapping("/generations/preview-status")
    fun previewStatus(@AuthenticationPrincipal userId: UUID): Map<String, Boolean> = mapOf("available" to generation.previewAvailable(userId))

    @GetMapping("/generations")
    fun list(@AuthenticationPrincipal userId: UUID, @RequestParam(defaultValue = "20") limit: Int): List<JobView> =
        generation.list(userId, limit)

    /** Ficheiros prontos a publicar (master 9:16, feed 4:5, capas). `ready=false` enquanto o worker os gera. */
    @GetMapping("/generations/{id}/export")
    fun export(@AuthenticationPrincipal userId: UUID, @PathVariable id: UUID): ExportView = exports.view(userId, id)

    @GetMapping("/generations/{id}")
    fun get(@AuthenticationPrincipal userId: UUID, @PathVariable id: UUID): JobView = generation.get(userId, id)
}
