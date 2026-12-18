package com.motionme.provider

import com.motionme.domain.JobType
import java.util.UUID

data class ProviderRequest(
    val jobId: UUID,
    val jobType: JobType,
    val photoUrl: String,
    val referenceVideoUrl: String,
    val sceneryPrompt: String?,
    val script: String?,
    /**
     * true = o resultado leva o som do video de referencia. Desligado por defeito (seguro): so um template curado e
     * explicitamente aprovado o liga. O som de videos enviados por utilizadores nunca e mantido (direitos de autor).
     */
    val keepOriginalSound: Boolean = false,
)

sealed interface ProviderStatus {
    data object Processing : ProviderStatus
    data class Succeeded(val resultUrl: String) : ProviderStatus
    data class Failed(val reason: String) : ProviderStatus
}

/**
 * Contrato do provedor de video IA (motion transfer / character swap + troca de cenario).
 * Cada vendor (Kling, Runway, Wan via fal/Replicate, etc.) vira um adapter que implementa isto.
 * submit() deve lancar excecao se o provedor recusar: o GenerationService estorna as moedas.
 */
interface VideoProvider {
    val name: String
    fun submit(request: ProviderRequest): String
    fun poll(providerJobId: String): ProviderStatus
}
