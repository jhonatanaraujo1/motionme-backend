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
