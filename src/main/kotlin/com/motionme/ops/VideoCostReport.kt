package com.motionme.ops

import com.motionme.config.AppProperties
import com.motionme.service.PersonPickPrice
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import java.sql.ResultSet
import java.time.Instant
import java.util.UUID

/** O id do pedido no fornecedor, sem o prefixo do adapter (swap:, rc:): e por ele que o custo encontra o video. */
internal object ProviderRequest {
    const val OF_JOB = "regexp_replace(j.provider_job_id, '^[a-z]+:', '')"
}

/** Um video. [costUsd] nulo = o fornecedor ainda nao fechou a conta deste pedido. Sem conta nem email: isto e para analisar custos, nao pessoas. */
data class VideoCostRow(
    val id: UUID, val at: Instant, val trend: String?, val line: String, val seconds: Int?, val status: String, val preview: Boolean, val coins: Int,
    val costUsd: Double?, val costCents: Double?, val expectedCents: Int?, val netCents: Double, val leftCents: Double?,
)

/** Medias so com videos que custaram dinheiro; [netCents] e [leftCents] somam so videos com custo ja apurado. */
data class VideoCostGroup(
    val key: String?, val videos: Long, val costed: Long, val failed: Long, val avgCents: Double?, val minCents: Double?, val maxCents: Double?,
    val centsPerSecond: Double?, val expectedCents: Int?, val aboveExpected: Long, val costCents: Double, val netCents: Double, val leftCents: Double,
)

data class VideoCostReport(
    val days: Int, val usdToEur: Double, val totals: VideoCostGroup, val byLine: List<VideoCostGroup>, val byTrend: List<VideoCostGroup>, val videos: List<VideoCostRow>,
)

/**
 * Custo REAL de cada video ao lado do que ele rendeu. So leitura.
 *
 * "Rendeu" = moedas gastas x valor liquido (sem IVA nem taxa do pagamento) de cada moeda DESSE cliente. O valor divide o que ele pagou por TODAS as
 * moedas que recebeu: moedas oferecidas nao sao receita e baixam a media. Video falhado (moedas devolvidas) e previa gratis renderam zero.
 */
@Service
class VideoCosts(private val jdbc: JdbcClient, private val props: AppProperties) {

    fun report(days: Int, limit: Int): VideoCostReport = VideoCostReport(
        days, props.ops.usdToEur, groups("NULL::text", days).firstOrNull() ?: EMPTY, groups("line", days), groups("trend", days), videos(days, limit),
    )

    private fun videos(days: Int, limit: Int): List<VideoCostRow> =
        query("SELECT id, created_at, trend, line, seconds, status, is_preview, coins_charged, usd, cost, expected, net, net - cost FROM video ORDER BY created_at DESC LIMIT :n", days)
            .param("n", limit).query { rs, _ ->
                VideoCostRow(
                    rs.getObject(1, UUID::class.java), rs.getTimestamp(2).toInstant(), rs.getString(3), rs.getString(4), rs.intOrNull(5), rs.getString(6), rs.getBoolean(7), rs.getInt(8),
                    rs.doubleOrNull(9), rs.doubleOrNull(10), rs.intOrNull(11), rs.getDouble(12), rs.doubleOrNull(13),
                )
            }.list()

    /** [key] e sempre uma constante desta classe, nunca texto do pedido. */
    private fun groups(key: String, days: Int): List<VideoCostGroup> = query(
        """SELECT $key, count(*), count(*) FILTER (WHERE cost > 0), count(*) FILTER (WHERE status = 'FAILED'),
                  avg(cost) FILTER (WHERE cost > 0), min(cost) FILTER (WHERE cost > 0), max(cost) FILTER (WHERE cost > 0),
                  sum(cost) FILTER (WHERE cost > 0 AND seconds > 0) / nullif(sum(seconds) FILTER (WHERE cost > 0), 0),
                  max(expected), count(*) FILTER (WHERE cost > expected),
                  coalesce(sum(cost), 0), coalesce(sum(net) FILTER (WHERE cost IS NOT NULL), 0), coalesce(sum(net - cost), 0)
           FROM video GROUP BY 1 ORDER BY 11 DESC, 2 DESC""",
        days,
    ).query { rs, _ ->
        VideoCostGroup(
            rs.getString(1), rs.getLong(2), rs.getLong(3), rs.getLong(4), rs.doubleOrNull(5), rs.doubleOrNull(6), rs.doubleOrNull(7),
            rs.doubleOrNull(8), rs.intOrNull(9), rs.getLong(10), rs.getDouble(11), rs.getDouble(12), rs.getDouble(13),
        )
    }.list()

    private fun query(select: String, days: Int) = jdbc.sql("$VIDEO $select")
        .param("d", days).param("rate", props.ops.usdToEur * 100)
        .param("vat", 1 + props.pricing.vatRate).param("fee", props.pricing.gatewayFeePct).param("fixed", props.pricing.gatewayFeeFixedCents)

    private fun ResultSet.intOrNull(i: Int): Int? = getInt(i).takeIf { !wasNull() }
    private fun ResultSet.doubleOrNull(i: Int): Double? = getDouble(i).takeIf { !wasNull() }

    private companion object {
        val EMPTY = VideoCostGroup(null, 0, 0, 0, null, null, null, null, null, 0, 0.0, 0.0, 0.0)

        /** Custos e receita em centimos de EUR. Um video que falhou antes de chegar ao fornecedor custou zero, nao "por apurar". */
        const val VIDEO = """
            WITH paid AS (
                SELECT user_id, sum(amount_cents / CAST(:vat AS double precision) - amount_cents * CAST(:fee AS double precision) - :fixed) AS net
                FROM payments WHERE status = 'PAID' GROUP BY user_id
            ), coin AS (
                SELECT l.user_id, greatest(max(paid.net), 0) / sum(l.amount) AS cents
                FROM ledger_entries l JOIN paid ON paid.user_id = l.user_id
                WHERE l.kind NOT IN ('DEBIT', 'REFUND') GROUP BY l.user_id HAVING sum(l.amount) > 0
            ), cost AS (
                SELECT request_id, sum(cost) AS usd FROM provider_costs GROUP BY request_id
            ), base AS (
                SELECT j.id, j.created_at, j.status, j.is_preview, j.coins_charged, t.title AS trend, t.duration_seconds AS seconds, ${PersonPickPrice.SQL_LINE_OF_JOB} AS line,
                       CASE WHEN j.provider_job_id IS NULL AND j.status = 'FAILED' THEN 0 ELSE cost.usd END AS usd,
                       CASE WHEN j.status = 'FAILED' THEN 0 ELSE j.coins_charged * coalesce(coin.cents, 0) END AS net,
                       CASE WHEN j.scenery_prompt IS NULL THEN 0 ELSE coalesce((SELECT est_provider_cost_cents FROM job_prices WHERE job_type = 'SCENERY_ADDON'), 0) END AS scenery
                FROM generation_jobs j LEFT JOIN templates t ON t.id = j.template_id
                LEFT JOIN cost ON cost.request_id = ${ProviderRequest.OF_JOB} LEFT JOIN coin ON coin.user_id = j.user_id
                WHERE j.created_at >= now() - make_interval(days => :d)
            ), video AS (
                SELECT b.*, b.usd * CAST(:rate AS double precision) AS cost, p.est_provider_cost_cents + b.scenery AS expected
                FROM base b LEFT JOIN job_prices p ON p.job_type = b.line
            )"""
    }
}
