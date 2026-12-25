package com.motionme.ops

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import java.sql.ResultSet
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class Windowed(val today: Long, val last7d: Long, val last30d: Long)
data class AccountsSummary(val total: Long, val confirmed: Long, val unconfirmed: Long, val deleted: Long, val created: Windowed, val active7d: Long)
data class VideosSummary(val created: Windowed, val succeeded30d: Long, val failed30d: Long, val running: Long, val previews30d: Long)
data class RevenueSummary(val paidCents: Windowed, val payments30d: Long, val buyers30d: Long, val refundedOrDisputed30d: Long)
data class TrafficSummary(val requests24h: Long, val serverErrors24h: Long, val clientErrors24h: Long, val avgMs: Double, val p95Ms: Double)
data class EmailSummary(val sent24h: Long, val failed24h: Long, val sent7d: Long, val failed7d: Long)
data class ErrorSummary(val today: Long, val last7d: Long, val kindsToday: Long)
data class AlertRow(val id: UUID, val key: String, val subject: String, val body: String, val createdAt: Instant)
data class BackupRow(
    val id: UUID, val fileName: String, val status: String, val trigger: String, val sizeBytes: Long, val tables: Int, val rows: Long,
    val error: String?, val startedAt: Instant, val finishedAt: Instant?, val deleted: Boolean,
)
data class Overview(
    val generatedAt: Instant, val fal: FalAccountView, val falSpend: Windowed3, val accounts: AccountsSummary, val videos: VideosSummary, val revenue: RevenueSummary,
    val traffic: TrafficSummary, val errors: ErrorSummary, val emails: EmailSummary, val alerts7d: Long, val lastAlert: AlertRow?, val lastBackup: BackupRow?,
    val daily: List<DayPoint>,
)
/** Dinheiro em USD (o fal cobra em dolares). */
data class Windowed3(val today: Double, val last7d: Double, val last30d: Double)
data class DayPoint(val day: LocalDate, val accounts: Long, val confirmed: Long, val videos: Long, val failed: Long, val falUsd: Double, val revenueCents: Long, val errors: Long)

data class AccountRow(val id: UUID, val email: String, val name: String?, val createdAt: Instant, val confirmedAt: Instant?, val blocked: Boolean, val videos: Long, val paidCents: Long)
data class AccountsReport(val summary: AccountsSummary, val accounts: List<AccountRow>)
data class GeneratorRow(
    /** Email nulo = a conta foi apagada pelo proprio (RGPD). */
    val id: UUID, val email: String?, val name: String?, val videos: Long, val succeeded: Long, val failed: Long, val previews: Long,
    val coins: Long, val falUsd: Double, val paidCents: Long, val lastAt: Instant,
)

data class CostByModel(val endpoint: String, val requests: Long, val usd: Double, val avgUsd: Double, val maxUsd: Double)
data class CostByType(val jobType: String, val videos: Long, val usd: Double, val avgUsd: Double, val maxUsd: Double, val estCents: Int?, val coins: Int?)
data class CostRow(val at: Instant, val endpoint: String, val usd: Double, val jobType: String?, val email: String?)
data class BalancePoint(val at: Instant, val balance: Double)
data class FalDay(val day: LocalDate, val usd: Double, val requests: Long)
data class FalReport(
    val account: FalAccountView, val spend: Windowed3, val daily: List<FalDay>, val balances: List<BalancePoint>, val byModel: List<CostByModel>, val byType: List<CostByType>,
    /** Gasto sem video correspondente no site: testes feitos fora dele ou com a mesma chave. */
    val outsideSiteUsd30d: Double, val recent: List<CostRow>,
)

data class TrafficBucket(val at: Instant, val requests: Long, val clientErrors: Long, val serverErrors: Long, val avgMs: Double)
data class RouteRow(val method: String, val route: String, val requests: Long, val clientErrors: Long, val serverErrors: Long, val avgMs: Double, val p95Ms: Double)
data class TrafficReport(val hours: Int, val requests: Long, val clientErrors: Long, val serverErrors: Long, val avgMs: Double, val p95Ms: Double, val buckets: List<TrafficBucket>, val routes: List<RouteRow>)

data class ErrorRow(
    val id: String, val source: String, val exception: String?, val message: String, val location: String?, val route: String?,
    val hits: Long, val hitsToday: Long, val firstSeen: Instant, val lastSeen: Instant,
)
data class ErrorDay(val day: LocalDate, val hits: Long)
data class ErrorsReport(val summary: ErrorSummary, val daily: List<ErrorDay>, val errors: List<ErrorRow>, val alerts: List<AlertRow>)
data class EmailKindRow(val kind: String, val sent: Long, val failed: Long)
data class EmailRow(val id: UUID, val kind: String, val recipient: String, val status: String, val error: String?, val createdAt: Instant)
data class EmailsReport(val summary: EmailSummary, val byKind: List<EmailKindRow>, val emails: List<EmailRow>)

/** Numeros do Ops. So leitura; o dia comeca a meia-noite de Lisboa. */
@Service
class OpsReports(private val jdbc: JdbcClient, private val fal: FalAccountWatcher) {

    fun overview(): Overview = Overview(
        Instant.now(), fal.view(), falSpend(), accounts(), videos(), revenue(), traffic24h(), errorSummary(), emailSummary(),
        one("SELECT count(*) FROM ops_alert_events WHERE created_at >= now() - interval '7 days'") { it.getLong(1) },
        alerts(1).firstOrNull(),
        jdbc.sql("$BACKUP_COLUMNS WHERE status = 'SUCCESS' AND deleted_at IS NULL ORDER BY started_at DESC LIMIT 1").query { rs, _ -> backup(rs) }.optional().orElse(null),
        daily(),
    )

    fun accounts(): AccountsSummary {
        val active = one("SELECT count(DISTINCT user_id) FROM refresh_tokens WHERE created_at >= now() - interval '7 days'") { it.getLong(1) }
        return one(
            """SELECT count(*) FILTER (WHERE deleted_at IS NULL), count(*) FILTER (WHERE deleted_at IS NULL AND email_verified_at IS NOT NULL),
                      count(*) FILTER (WHERE deleted_at IS NULL AND email_verified_at IS NULL), count(*) FILTER (WHERE deleted_at IS NOT NULL),
                      ${windows("created_at")} FROM users""",
        ) { AccountsSummary(it.getLong(1), it.getLong(2), it.getLong(3), it.getLong(4), Windowed(it.getLong(5), it.getLong(6), it.getLong(7)), active) }
    }

    fun accountsReport(filter: String, limit: Int): AccountsReport {
        val where = when (filter) {
            "confirmed" -> "AND u.email_verified_at IS NOT NULL"
            "unconfirmed" -> "AND u.email_verified_at IS NULL"
            else -> ""
        }
        val rows = jdbc.sql(
            """SELECT u.id, u.email, u.full_name, u.created_at, u.email_verified_at, u.blocked_at IS NOT NULL,
                      (SELECT count(*) FROM generation_jobs j WHERE j.user_id = u.id), (SELECT coalesce(sum(amount_cents), 0) FROM payments p WHERE p.user_id = u.id AND p.status = 'PAID')
               FROM users u WHERE u.deleted_at IS NULL $where ORDER BY u.created_at DESC LIMIT :n""",
        ).param("n", limit).query { rs, _ ->
            AccountRow(rs.uuid(1), rs.getString(2), rs.getString(3), rs.instant(4), rs.instantOrNull(5), rs.getBoolean(6), rs.getLong(7), rs.getLong(8))
        }.list()
        return AccountsReport(accounts(), rows)
    }

    /** Quem gera mais videos, com o que custou no fal e o que pagou no mesmo periodo. */
    fun generators(days: Int, limit: Int): List<GeneratorRow> = jdbc.sql(
        """SELECT u.id, CASE WHEN u.deleted_at IS NULL THEN u.email END, u.full_name, count(*), count(*) FILTER (WHERE j.status = 'SUCCEEDED'),
                  count(*) FILTER (WHERE j.status = 'FAILED'), count(*) FILTER (WHERE j.is_preview), coalesce(sum(j.coins_charged) FILTER (WHERE j.status <> 'FAILED'), 0),
                  coalesce(sum(c.usd), 0), max(j.created_at),
                  (SELECT coalesce(sum(p.amount_cents), 0) FROM payments p WHERE p.user_id = u.id AND p.status = 'PAID' AND p.paid_at >= now() - make_interval(days => :d))
           FROM generation_jobs j JOIN users u ON u.id = j.user_id LEFT JOIN $COST_PER_REQUEST c ON c.request_id = $JOB_REQUEST
           WHERE j.created_at >= now() - make_interval(days => :d)
           GROUP BY u.id ORDER BY count(*) DESC, max(j.created_at) DESC LIMIT :n""",
    ).param("d", days).param("n", limit).query { rs, _ ->
        GeneratorRow(rs.uuid(1), rs.getString(2), rs.getString(3), rs.getLong(4), rs.getLong(5), rs.getLong(6), rs.getLong(7), rs.getLong(8), rs.getDouble(9), rs.getLong(11), rs.instant(10))
    }.list()

    fun falReport(): FalReport {
        val daily = jdbc.sql(
            """SELECT d::date, coalesce(sum(c.cost), 0), count(c.request_id) FROM $DAYS
               LEFT JOIN provider_costs c ON c.provider = 'fal' AND (c.occurred_at AT TIME ZONE '$TZ')::date = d::date GROUP BY d ORDER BY d""",
        ).query { rs, _ -> FalDay(rs.day(1), rs.getDouble(2), rs.getLong(3)) }.list()
        val balances = jdbc.sql("SELECT checked_at, balance FROM provider_balances WHERE provider = 'fal' AND checked_at >= now() - interval '30 days' ORDER BY checked_at")
            .query { rs, _ -> BalancePoint(rs.instant(1), rs.getDouble(2)) }.list()
        val byModel = jdbc.sql("SELECT endpoint_id, count(*), sum(cost), avg(cost), max(cost) FROM provider_costs WHERE occurred_at >= now() - interval '30 days' GROUP BY 1 ORDER BY 3 DESC")
            .query { rs, _ -> CostByModel(rs.getString(1), rs.getLong(2), rs.getDouble(3), rs.getDouble(4), rs.getDouble(5)) }.list()
        val byType = jdbc.sql(
            """SELECT ${com.motionme.service.PersonPickPrice.SQL_LINE_OF_JOB}, count(*), sum(c.usd), avg(c.usd), max(c.usd), max(p.est_provider_cost_cents), max(p.coins)
               FROM generation_jobs j JOIN $COST_PER_REQUEST c ON c.request_id = $JOB_REQUEST LEFT JOIN job_prices p ON p.job_type = ${com.motionme.service.PersonPickPrice.SQL_LINE_OF_JOB}
               WHERE j.created_at >= now() - interval '90 days' GROUP BY 1 ORDER BY 3 DESC""",
        ).query { rs, _ -> CostByType(rs.getString(1), rs.getLong(2), rs.getDouble(3), rs.getDouble(4), rs.getDouble(5), rs.intOrNull(6), rs.intOrNull(7)) }.list()
        val outside = one(
            """SELECT coalesce(sum(c.cost), 0) FROM provider_costs c WHERE c.occurred_at >= now() - interval '30 days'
               AND NOT EXISTS (SELECT 1 FROM generation_jobs j WHERE $JOB_REQUEST = c.request_id)""",
        ) { it.getDouble(1) }
        val recent = jdbc.sql(
            """SELECT c.occurred_at, c.endpoint_id, c.cost, ${com.motionme.service.PersonPickPrice.SQL_LINE_OF_JOB}, CASE WHEN u.deleted_at IS NULL THEN u.email END
               FROM provider_costs c LEFT JOIN generation_jobs j ON $JOB_REQUEST = c.request_id LEFT JOIN users u ON u.id = j.user_id
               ORDER BY c.occurred_at DESC LIMIT 50""",
        ).query { rs, _ -> CostRow(rs.instant(1), rs.getString(2), rs.getDouble(3), rs.getString(4), rs.getString(5)) }.list()
        return FalReport(fal.view(), falSpend(), daily, balances, byModel, byType, outside, recent)
    }

    fun traffic(hours: Int): TrafficReport {
        // Ate 2 dias ve-se por hora; mais do que isso, por dia.
        val unit = if (hours <= 48) "hour" else "day"
        val buckets = jdbc.sql(
            """SELECT date_trunc('$unit', created_at, '$TZ'), count(*), count(*) FILTER (WHERE status BETWEEN 400 AND 499), count(*) FILTER (WHERE status >= 500), avg(duration_ms)
               FROM request_log WHERE created_at >= now() - make_interval(hours => :h) GROUP BY 1 ORDER BY 1""",
        ).param("h", hours).query { rs, _ -> TrafficBucket(rs.instant(1), rs.getLong(2), rs.getLong(3), rs.getLong(4), rs.getDouble(5)) }.list()
        val routes = jdbc.sql(
            """SELECT method, route, count(*), count(*) FILTER (WHERE status BETWEEN 400 AND 499), count(*) FILTER (WHERE status >= 500), avg(duration_ms),
                      percentile_cont(0.95) WITHIN GROUP (ORDER BY duration_ms)
               FROM request_log WHERE created_at >= now() - make_interval(hours => :h) GROUP BY 1, 2 ORDER BY 3 DESC LIMIT 40""",
        ).param("h", hours).query { rs, _ -> RouteRow(rs.getString(1), rs.getString(2), rs.getLong(3), rs.getLong(4), rs.getLong(5), rs.getDouble(6), rs.getDouble(7)) }.list()
        val t = trafficTotals(hours)
        return TrafficReport(hours, t.requests24h, t.clientErrors24h, t.serverErrors24h, t.avgMs, t.p95Ms, buckets, routes)
    }

    fun errors(): ErrorsReport {
        val daily = jdbc.sql("SELECT d::date, coalesce(sum(e.hits), 0) FROM $DAYS LEFT JOIN app_error_days e ON e.day = d::date GROUP BY d ORDER BY d")
            .query { rs, _ -> ErrorDay(rs.day(1), rs.getLong(2)) }.list()
        val rows = jdbc.sql(
            """SELECT e.fingerprint, e.source, e.exception, e.message, e.location, e.route, e.hits, coalesce(t.hits, 0), e.first_seen, e.last_seen
               FROM app_errors e LEFT JOIN app_error_days t ON t.fingerprint = e.fingerprint AND t.day = $TODAY ORDER BY e.last_seen DESC LIMIT 100""",
        ).query { rs, _ ->
            ErrorRow(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getLong(7), rs.getLong(8), rs.instant(9), rs.instant(10))
        }.list()
        return ErrorsReport(errorSummary(), daily, rows, alerts(50))
    }

    fun emails(): EmailsReport {
        val kinds = jdbc.sql("SELECT kind, count(*) FILTER (WHERE status = 'SENT'), count(*) FILTER (WHERE status = 'FAILED') FROM email_log WHERE created_at >= now() - interval '30 days' GROUP BY 1 ORDER BY count(*) DESC")
            .query { rs, _ -> EmailKindRow(rs.getString(1), rs.getLong(2), rs.getLong(3)) }.list()
        val rows = jdbc.sql("SELECT id, kind, recipient, status, error, created_at FROM email_log ORDER BY created_at DESC LIMIT 100")
            .query { rs, _ -> EmailRow(rs.uuid(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.instant(6)) }.list()
        return EmailsReport(emailSummary(), kinds, rows)
    }

    fun backups(): List<BackupRow> = jdbc.sql("$BACKUP_COLUMNS ORDER BY started_at DESC LIMIT 60").query { rs, _ -> backup(rs) }.list()

    private fun alerts(limit: Int): List<AlertRow> = jdbc.sql("SELECT id, alert_key, subject, body, created_at FROM ops_alert_events ORDER BY created_at DESC LIMIT :n").param("n", limit)
        .query { rs, _ -> AlertRow(rs.uuid(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.instant(5)) }.list()

    private fun videos(): VideosSummary = one(
        """SELECT ${windows("created_at")}, count(*) FILTER (WHERE status = 'SUCCEEDED' AND created_at >= now() - interval '30 days'),
                  count(*) FILTER (WHERE status = 'FAILED' AND created_at >= now() - interval '30 days'), count(*) FILTER (WHERE status IN ('PENDING', 'PROCESSING')),
                  count(*) FILTER (WHERE is_preview AND created_at >= now() - interval '30 days') FROM generation_jobs""",
    ) { VideosSummary(Windowed(it.getLong(1), it.getLong(2), it.getLong(3)), it.getLong(4), it.getLong(5), it.getLong(6), it.getLong(7)) }

    private fun revenue(): RevenueSummary = one(
        """SELECT ${sums("amount_cents", "paid_at", "status = 'PAID'")}, count(*) FILTER (WHERE status = 'PAID' AND paid_at >= now() - interval '30 days'),
                  count(DISTINCT user_id) FILTER (WHERE status = 'PAID' AND paid_at >= now() - interval '30 days'),
                  count(*) FILTER (WHERE status IN ('REFUNDED', 'DISPUTED') AND reversed_at >= now() - interval '30 days') FROM payments""",
    ) { RevenueSummary(Windowed(it.getLong(1), it.getLong(2), it.getLong(3)), it.getLong(4), it.getLong(5), it.getLong(6)) }

    private fun falSpend(): Windowed3 = one("SELECT ${sums("cost", "occurred_at", "provider = 'fal'")} FROM provider_costs") { Windowed3(it.getDouble(1), it.getDouble(2), it.getDouble(3)) }

    private fun traffic24h(): TrafficSummary = trafficTotals(24)

    private fun trafficTotals(hours: Int): TrafficSummary = jdbc.sql(
        """SELECT count(*), count(*) FILTER (WHERE status >= 500), count(*) FILTER (WHERE status BETWEEN 400 AND 499), coalesce(avg(duration_ms), 0),
                  coalesce(percentile_cont(0.95) WITHIN GROUP (ORDER BY duration_ms), 0) FROM request_log WHERE created_at >= now() - make_interval(hours => :h)""",
    ).param("h", hours).query { rs, _ -> TrafficSummary(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getDouble(4), rs.getDouble(5)) }.single()

    private fun errorSummary(): ErrorSummary = one(
        "SELECT coalesce(sum(hits) FILTER (WHERE day = $TODAY), 0), coalesce(sum(hits) FILTER (WHERE day > $TODAY - 7), 0), count(*) FILTER (WHERE day = $TODAY) FROM app_error_days",
    ) { ErrorSummary(it.getLong(1), it.getLong(2), it.getLong(3)) }

    private fun emailSummary(): EmailSummary = one(
        """SELECT count(*) FILTER (WHERE status = 'SENT' AND created_at >= now() - interval '24 hours'), count(*) FILTER (WHERE status = 'FAILED' AND created_at >= now() - interval '24 hours'),
                  count(*) FILTER (WHERE status = 'SENT'), count(*) FILTER (WHERE status = 'FAILED') FROM email_log WHERE created_at >= now() - interval '7 days'""",
    ) { EmailSummary(it.getLong(1), it.getLong(2), it.getLong(3), it.getLong(4)) }

    private fun daily(): List<DayPoint> = jdbc.sql(
        """WITH days AS (SELECT d::date AS day FROM $DAYS),
             a AS (SELECT (created_at AT TIME ZONE '$TZ')::date AS day, count(*) AS n, count(email_verified_at) AS ok FROM users WHERE created_at >= now() - interval '31 days' GROUP BY 1),
             v AS (SELECT (created_at AT TIME ZONE '$TZ')::date AS day, count(*) AS n, count(*) FILTER (WHERE status = 'FAILED') AS bad FROM generation_jobs WHERE created_at >= now() - interval '31 days' GROUP BY 1),
             c AS (SELECT (occurred_at AT TIME ZONE '$TZ')::date AS day, sum(cost) AS usd FROM provider_costs WHERE provider = 'fal' AND occurred_at >= now() - interval '31 days' GROUP BY 1),
             p AS (SELECT (paid_at AT TIME ZONE '$TZ')::date AS day, sum(amount_cents) AS cents FROM payments WHERE status = 'PAID' AND paid_at >= now() - interval '31 days' GROUP BY 1),
             e AS (SELECT day, sum(hits) AS hits FROM app_error_days GROUP BY 1)
           SELECT days.day, coalesce(a.n, 0), coalesce(a.ok, 0), coalesce(v.n, 0), coalesce(v.bad, 0), coalesce(c.usd, 0), coalesce(p.cents, 0), coalesce(e.hits, 0)
           FROM days LEFT JOIN a USING (day) LEFT JOIN v USING (day) LEFT JOIN c USING (day) LEFT JOIN p USING (day) LEFT JOIN e USING (day) ORDER BY days.day""",
    ).query { rs, _ -> DayPoint(rs.day(1), rs.getLong(2), rs.getLong(3), rs.getLong(4), rs.getLong(5), rs.getDouble(6), rs.getLong(7), rs.getLong(8)) }.list()

    private fun <T : Any> one(sql: String, map: (ResultSet) -> T): T = jdbc.sql(sql).query { rs, _ -> map(rs) }.single()

    private fun backup(rs: ResultSet) = BackupRow(
        rs.uuid(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getLong(5), rs.getInt(6), rs.getLong(7), rs.getString(8), rs.instant(9), rs.instantOrNull(10), rs.getBoolean(11),
    )

    private fun ResultSet.uuid(i: Int): UUID = getObject(i, UUID::class.java)
    private fun ResultSet.instant(i: Int): Instant = getTimestamp(i).toInstant()
    private fun ResultSet.instantOrNull(i: Int): Instant? = getTimestamp(i)?.toInstant()
    private fun ResultSet.day(i: Int): LocalDate = getObject(i, LocalDate::class.java)
    private fun ResultSet.intOrNull(i: Int): Int? = getInt(i).takeIf { !wasNull() }

    /** Tudo o que aqui entra no SQL por texto e constante deste ficheiro; valores do pedido vao sempre por parametro. */
    private companion object {
        const val TZ = "Europe/Lisbon"
        const val TODAY = "(now() AT TIME ZONE '$TZ')::date"
        const val MIDNIGHT = "($TODAY::timestamp AT TIME ZONE '$TZ')"
        const val DAYS = "generate_series($TODAY - 29, $TODAY, interval '1 day') AS d"
        const val BACKUP_COLUMNS = "SELECT id, file_name, status, trigger_type, size_bytes, table_count, row_count, error, started_at, finished_at, deleted_at IS NOT NULL FROM backup_dumps"
        /** O id do pedido no fal, sem o prefixo do adapter (swap:, rc:). */
        const val JOB_REQUEST = ProviderRequest.OF_JOB
        const val COST_PER_REQUEST = "(SELECT request_id, sum(cost) AS usd FROM provider_costs GROUP BY request_id)"

        fun windows(column: String) = "count(*) FILTER (WHERE $column >= $MIDNIGHT), count(*) FILTER (WHERE $column >= now() - interval '7 days'), count(*) FILTER (WHERE $column >= now() - interval '30 days')"

        fun sums(value: String, column: String, only: String) =
            listOf(MIDNIGHT, "now() - interval '7 days'", "now() - interval '30 days'").joinToString(", ") { "coalesce(sum($value) FILTER (WHERE $only AND $column >= $it), 0)" }
    }
}
