package com.motionme.service

import com.motionme.exception.BadRequestException
import com.motionme.exception.NotFoundException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import java.util.UUID

/** Visao PUBLICA do template: nao inclui a chave de storage do video de referencia nem a base de direitos. */
data class TemplateView(
    val id: UUID,
    val slug: String,
    val title: String,
    val category: String,
    val badge: String?,
    val previewUrl: String,
    val durationSeconds: Int,
    /** true = o utilizador pode escolher "No video do trend" (troca de pessoa) neste template. */
    val supportsSwap: Boolean = false,
    /** true = o video de pre-visualizacao e horizontal (16:9): o site desenha o cartao deitado, sem barras pretas. */
    val landscapePreview: Boolean = false,
    /** Quem aparece no video e pode ser substituido. Vazio = o cliente nao escolhe (ou a escolha esta desligada). */
    val people: List<PersonView> = emptyList(),
    /** Quantas dessas pessoas o cliente pode trocar de uma vez, cada uma com a sua foto. 0 = sem escolha de pessoa. */
    val maxPeople: Int = 0,
    /** Moedas de "No video do trend" NESTE trend (depende da duracao). null = sem escolha de pessoa. E o que o backend cobra. */
    val pickCoins: Int? = null,
)

/** Uma pessoa do video do trend. So o necessario para o ecra: o ponto usado pelo fornecedor nunca sai pela API. */
data class PersonView(val id: UUID, val position: Int, val label: String, val thumbUrl: String)

/** Uso interno (geracao): carrega a chave do video de referencia, que nunca sai pela API. */
data class TemplateRef(val id: UUID, val referenceStorageKey: String, val keepsOriginalSound: Boolean = false, val durationSeconds: Int = 10)

@Service
class TemplateService(private val jdbc: JdbcClient, private val personPick: PersonPickGate) {

    fun list(category: String?, limit: Int): List<TemplateView> {
        val cat = category?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (cat != null && !CATEGORY.matches(cat)) throw BadRequestException("Invalid category")
        return jdbc.sql(
            """SELECT id, slug, title, category, badge, preview_url, duration_seconds, supports_swap, landscape_preview
               FROM templates
               WHERE active AND (CAST(:c AS varchar) IS NULL OR category = :c)
               ORDER BY sort_order, created_at DESC
               LIMIT :l""",
        ).param("c", cat).param("l", limit.coerceIn(1, 100))
            .query { rs, _ ->
                TemplateView(
                    rs.getObject("id", UUID::class.java), rs.getString("slug"), rs.getString("title"),
                    rs.getString("category"), rs.getString("badge"), rs.getString("preview_url"),
                    rs.getInt("duration_seconds"),
                    rs.getBoolean("supports_swap"),
                    rs.getBoolean("landscape_preview"),
                )
            }.list().let(::withPeople)
    }

    /** Junta as pessoas de cada trend (uma so consulta). Sem o interruptor ligado, ninguem as ve. */
    private fun withPeople(templates: List<TemplateView>): List<TemplateView> {
        if (templates.isEmpty()) return templates
        val prices = personPick.activePrices()
        if (prices.isEmpty()) return templates
        // So trends que mantem o som original: nenhum dos motores (H3 Max, Magic Hour) tem interruptor de som, o resultado
        // leva sempre o audio do video de referencia, e esse audio so pode sair onde esta aprovado (V24/V31).
        val byTemplate = jdbc.sql(
            """SELECT p.id, p.template_id, p.position, p.label, p.thumb_path
               FROM template_people p JOIN templates t ON t.id = p.template_id
               WHERE p.template_id IN (:ids) AND t.keeps_original_sound
               ORDER BY p.template_id, p.position""",
        )
            .param("ids", templates.map { it.id })
            .query { rs, _ -> rs.getObject(2, UUID::class.java) to PersonView(rs.getObject(1, UUID::class.java), rs.getInt(3), rs.getString(4), rs.getString(5)) }
            .list().groupBy({ it.first }, { it.second })
        val max = personPick.maxPeople()
        return templates.map { t ->
            val people = byTemplate[t.id]
            // Sem preco ativo para esta duracao o trend nao oferece a escolha (e o create recusa-a): nunca se mostra o que nao se vende.
            val coins = prices[PersonPickPrice.line(t.durationSeconds)]
            if (people == null || coins == null) t else t.copy(people = people, maxPeople = minOf(people.size, max), pickCoins = coins)
        }
    }

    /**
     * Como o fornecedor escolhe a pessoa [personId] DESTE trend (ponto para a Magic Hour, descricao em ingles para o H3 Max).
     * Pessoa de outro trend, ou de um trend sem som original aprovado = null. Uso interno: nunca sai pela API.
     */
    fun target(templateId: UUID, personId: UUID): com.motionme.provider.PersonTarget? =
        jdbc.sql(
            """SELECT p.point_x, p.point_y, p.point_seconds, p.prompt_en, p.position
               FROM template_people p JOIN templates t ON t.id = p.template_id
               WHERE p.id = :p AND p.template_id = :t AND t.keeps_original_sound""",
        ).param("p", personId).param("t", templateId)
            .query { rs, _ -> com.motionme.provider.PersonTarget(rs.getInt(1), rs.getInt(2), rs.getDouble(3), rs.getString(4), rs.getInt(5)) }.optional().orElse(null)

    /** Quantas pessoas tem o video deste trend (para o texto ao fornecedor dizer se sobram pessoas que ficam como estao). */
    fun peopleCount(templateId: UUID): Int =
        jdbc.sql("SELECT count(*) FROM template_people WHERE template_id = :t").param("t", templateId).query { rs, _ -> rs.getInt(1) }.single()

    /** Template inativo ou inexistente => 404 (mesmo erro para os dois: nao revela o catalogo oculto). */
    fun requireActive(id: UUID): TemplateRef =
        jdbc.sql("SELECT id, reference_storage_key, keeps_original_sound, duration_seconds FROM templates WHERE id = :id AND active")
            .param("id", id)
            .query { rs, _ -> TemplateRef(rs.getObject(1, UUID::class.java), rs.getString(2), rs.getBoolean(3), rs.getInt(4)) }
            .optional().orElseThrow { NotFoundException("Template not found") }

    fun supportsSwap(id: UUID): Boolean =
        jdbc.sql("SELECT supports_swap FROM templates WHERE id = :id AND active").param("id", id)
            .query { rs, _ -> rs.getBoolean(1) }.optional().orElseThrow { NotFoundException("Template not found") }

    private companion object {
        val CATEGORY = Regex("^[a-z0-9-]{1,32}$")
    }
}
