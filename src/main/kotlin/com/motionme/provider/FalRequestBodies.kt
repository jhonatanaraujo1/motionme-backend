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
     * H3 Max Recast ("escolha da pessoa"): UMA foto de referencia por pessoa nova, por ordem da posicao no video
     * (esquerda -> direita, que e tambem a ordem por defeito do modelo). O texto diz quem passa a ser quem e que as outras
     * pessoas ficam como no original. O endpoint nao tem interruptor de som: mantem sempre o som do video de referencia.
     */
    fun recast(request: ProviderRequest, resolution: String): MutableMap<String, Any> {
        val people = request.people()
        val body = linkedMapOf<String, Any>(
            "video_url" to request.referenceVideoUrl,
            "reference_image_urls" to people.map { it.photoUrl }.ifEmpty { listOf(request.photoUrl) },
            "resolution" to resolution,
            "enable_safety_checker" to true,
        )
        recastPrompt(people.map { it.target.description }, request.peopleInTrend)?.let { body["prompt"] = it }
        return body
    }

    /**
     * Sem descricao de TODAS as pessoas a trocar nao ha texto (o modelo troca as principais, da esquerda para a direita:
     * verificado no teste real com uma pessoa). Com mais de uma: "troca A pela imagem 1 e B pela imagem 2".
     */
    internal fun recastPrompt(descriptions: List<String?>, peopleInTrend: Int?): String? {
        val d = descriptions.map { it?.trim().orEmpty() }
        if (d.isEmpty() || d.any { it.isEmpty() }) return null
        // Sobram pessoas no video (ou nao se sabe quantas): ficam como no original.
        val keepOthers = peopleInTrend == null || d.size < peopleInTrend
        val tail = if (keepOthers) " Keep every other person exactly as in the original video." else ""
        return if (d.size == 1) {
            "Replace only ${d[0]} with the person in the reference photo, keeping that person's exact face identity.$tail"
        } else {
            "Replace " + d.mapIndexed { i, who -> "$who with the person in reference image ${i + 1}" }.joinToString(", and ") +
                ", keeping each person's exact face identity.$tail"
        }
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
