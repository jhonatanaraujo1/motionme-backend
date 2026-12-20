package com.motionme.provider

/**
 * Corpos JSON dos pedidos ao fal.ai, separados do cliente HTTP para se poderem testar SEM rede, sem chave e sem gastar.
 * Regra do som: o fal so mantem o som do video de referencia; o desligado e o valor seguro (ver ProviderRequest.keepOriginalSound).
 */
internal object FalRequestBodies {
    /** Kling Motion Control ("Na minha foto"). */
    fun motionTransfer(request: ProviderRequest): MutableMap<String, Any> {
        val body = linkedMapOf<String, Any>(
            "image_url" to request.photoUrl,
            "video_url" to request.referenceVideoUrl,
            // 'video': a orientacao segue o video de referencia (melhor para danca, ate 30 s).
            "character_orientation" to "video",
            "keep_original_sound" to request.keepOriginalSound,
            "enable_safety_checker" to true,
        )
        request.sceneryPrompt?.takeIf { it.isNotBlank() }?.let { body["prompt"] = it }
        return body
    }

    /**
     * H3 Max Recast ("escolha da pessoa"): UMA foto de referencia por pessoa nova. Sem [PersonTarget.description] o modelo
     * troca a pessoa principal (verificado); com ela, so a pessoa descrita e as outras ficam como no original.
     * O endpoint nao tem interruptor de som: mantem sempre o som do video de referencia.
     */
    fun recast(request: ProviderRequest, resolution: String): MutableMap<String, Any> {
        val body = linkedMapOf<String, Any>(
            "video_url" to request.referenceVideoUrl,
            "reference_image_urls" to listOf(request.photoUrl),
            "resolution" to resolution,
            "enable_safety_checker" to true,
        )
        request.target?.description?.takeIf { it.isNotBlank() }?.let {
            body["prompt"] = "Replace only $it with the person in the reference photo, keeping that person's exact face identity. " +
                "Keep every other person exactly as in the original video."
        }
        return body
    }

    /** PixVerse Swap em modo person ("No video do trend"): mantem cenario e coreografia do video, troca a pessoa pela da foto. */
    fun swap(request: ProviderRequest): MutableMap<String, Any> = linkedMapOf(
        "image_url" to request.photoUrl,
        "video_url" to request.referenceVideoUrl,
        "mode" to "person",
        "resolution" to "720p",
        "original_sound_switch" to request.keepOriginalSound,
        "enable_safety_checker" to true,
    )
}
