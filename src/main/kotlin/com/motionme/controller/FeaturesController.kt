package com.motionme.controller

import com.motionme.config.AppProperties
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** `watermark`: ALL (todos os videos levam a marca), PREVIEW (so a previa gratis) ou OFF. */
data class FeaturesView(val watermark: String)

/**
 * O que o ecra precisa de saber para NAO prometer o que o produto nao faz (ex.: avisar da marca de agua so quando ela existe).
 * Publico e sem dados do utilizador, como /pricing. Nao expoe segredos nem custos.
 */
@RestController
@RequestMapping("/api/v1/features")
class FeaturesController(private val props: AppProperties) {
    @GetMapping
    fun get() = FeaturesView(props.watermark.mode.name)
}
