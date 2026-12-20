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
    /** Quem substituir no video do trend (so CHARACTER_REPLACE). */
    val target: PersonTarget? = null,
    /** Duracao do video do trend, em segundos (o fornecedor pede o fim do clip). */
    val durationSeconds: Int? = null,
)

/**
 * Quem substituir no video original. Magic Hour escolhe por PONTO (pixeis, segundo); o H3 Max da fal escolhe por ORDEM
 * (esquerda para a direita) ou por TEXTO: [description] (em ingles, ex.: "the man in the t-shirt on the right"), so nos
 * trends com mais de uma pessoa. Sem descricao = o modelo troca a pessoa principal (verificado no teste real).
 */
data class PersonTarget(val x: Int, val y: Int, val seconds: Double, val description: String? = null)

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
    /** true = este provedor sabe trocar a pessoa ESCOLHIDA do video (CHARACTER_REPLACE). Desligado por defeito. */
    val supportsPersonPick: Boolean get() = false
    fun submit(request: ProviderRequest): String
    fun poll(providerJobId: String): ProviderStatus
}
