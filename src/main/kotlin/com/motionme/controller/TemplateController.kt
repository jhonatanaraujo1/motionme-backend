package com.motionme.controller

import com.motionme.service.TemplateService
import com.motionme.service.TemplateView
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * Catalogo de trends. PUBLICO de proposito (ADR-016): a landing e a propria ferramenta e mostra as trends antes do
 * cadastro. So leitura, sem dados do usuario, limite de 100 itens.
 */
@RestController
@RequestMapping("/api/v1/templates")
class TemplateController(private val templates: TemplateService) {
    @GetMapping
    fun list(
        @RequestParam(required = false) category: String?,
        @RequestParam(defaultValue = "50") limit: Int,
    ): List<TemplateView> = templates.list(category, limit)
}
