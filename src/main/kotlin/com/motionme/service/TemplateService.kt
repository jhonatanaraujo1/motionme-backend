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
        if (templates.isEmpty() || !personPick.enabled()) return templates
        val byTemplate = jdbc.sql("SELECT id, template_id, position, label, thumb_path FROM template_people WHERE template_id IN (:ids) ORDER BY template_id, position")
            .param("ids", templates.map { it.id })
            .query { rs, _ -> rs.getObject(2, UUID::class.java) to PersonView(rs.getObject(1, UUID::class.java), rs.getInt(3), rs.getString(4), rs.getString(5)) }
            .list().groupBy({ it.first }, { it.second })
        return templates.map { t -> byTemplate[t.id]?.let { t.copy(people = it) } ?: t }
    }

    /** O ponto da pessoa [personId] DESTE trend (pessoa de outro trend = null). Uso interno: nunca sai pela API. */
    fun target(templateId: UUID, personId: UUID): com.motionme.provider.PersonTarget? =
        jdbc.sql("SELECT point_x, point_y, point_seconds FROM template_people WHERE id = :p AND template_id = :t")
            .param("p", personId).param("t", templateId)
            .query { rs, _ -> com.motionme.provider.PersonTarget(rs.getInt(1), rs.getInt(2), rs.getDouble(3)) }.optional().orElse(null)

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
