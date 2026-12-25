package com.motionme.ops

import com.motionme.config.AppProperties
import com.motionme.service.OpsAlerts
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.Locale

enum class BalanceLevel { OK, WARN, CRITICAL, UNKNOWN }

data class VideosLeft(val jobType: String, val coins: Int, val estCostCents: Int, val videos: Int)

data class FalAccountView(
    /** Ultimo saldo conhecido. Nulo = nunca foi possivel ler. */
    val balance: Double?, val currency: String, val level: BalanceLevel,
    val checkedAt: Instant?,
    /** Preenchido quando a ULTIMA leitura falhou: o saldo mostrado pode estar desatualizado. */
    val error: FalReadError?,
    val warnAt: Double, val criticalAt: Double,
    val avgPerDay7d: Double, val daysLeft: Double?,
    /** Cambio com que os custos previstos (EUR) se comparam com o saldo (USD). */
    val usdToEur: Double,
    val videosLeft: List<VideosLeft>,
)

/**
 * Sabe quanto resta no fal ANTES de acabar: le o saldo de 10 em 10 minutos, guarda o historico e o custo real de cada
 * pedido, e avisa quando esta a acabar. Sem saldo o fal recusa tudo, e quem paga a experiencia e o cliente.
 * Nunca carrega saldo: isso e dinheiro e fica SEMPRE para uma pessoa (VALIDACAO HUMANA).
 */
@Service
class FalAccountWatcher(
    private val fal: FalBillingClient,
    private val jdbc: JdbcClient,
    private val template: JdbcTemplate,
    private val alerts: OpsAlerts,
    private val props: AppProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    @Volatile private var lastRead: Instant = Instant.EPOCH
    @Volatile private var lastError: FalReadError? = null

    @Scheduled(fixedDelay = 600_000, initialDelay = 45_000)
    fun run() {
        try {
            refreshBalance()
            syncCosts()
            check()
        } catch (e: Exception) {
            log.error("event=fal_watch_failed", e)
        }
    }

    /** Le agora se a ultima leitura ja tem mais de um minuto (abrir o painel varias vezes nao martela o fal). */
    @Synchronized
    fun refreshBalance(force: Boolean = false) {
        if (!force && Duration.between(lastRead, Instant.now()) < FRESH) return
        lastRead = Instant.now()
        when (val r = fal.balance()) {
            is FalRead.Failed -> lastError = r.error
            is FalRead.Ok -> {
                lastError = null
                // Uma linha quando muda ou, se nao mudar, de hora a hora: o historico nao cresce a toa.
                jdbc.sql(
                    """INSERT INTO provider_balances (provider, balance, currency)
                       SELECT 'fal', :b, :c WHERE NOT EXISTS (
                         SELECT 1 FROM (SELECT balance, checked_at FROM provider_balances WHERE provider = 'fal' ORDER BY checked_at DESC LIMIT 1) l
                         WHERE l.balance = round(:b, 4) AND l.checked_at > now() - interval '1 hour')""",
                ).param("b", r.value.amount).param("c", r.value.currency).update()
                confirmedAt = lastRead
            }
        }
    }

    /** Ultima vez que o fal respondeu com o saldo (a linha na base pode ser mais antiga, se o valor nao mudou). */
    @Volatile private var confirmedAt: Instant? = null

    /** Traz os custos novos. Recua 2 dias porque o fal pode fechar o custo de um pedido mais tarde. */
    fun syncCosts(): Int {
        val last = jdbc.sql("SELECT max(occurred_at) FROM provider_costs WHERE provider = 'fal'")
            .query { rs, _ -> rs.getTimestamp(1)?.toInstant() }.list().firstOrNull()
        val since = (last?.minus(Duration.ofDays(2)) ?: Instant.now().minus(Duration.ofDays(89)))
        val events = when (val r = fal.costsSince(since)) {
            is FalRead.Failed -> return 0
            is FalRead.Ok -> r.value
        }
        if (events.isEmpty()) return 0
        template.batchUpdate(
            """INSERT INTO provider_costs (request_id, endpoint_id, provider, occurred_at, quantity, unit, cost, currency)
               VALUES (?, ?, 'fal', ?, ?, ?, ?, 'USD')
               ON CONFLICT (request_id, endpoint_id) DO UPDATE SET occurred_at = EXCLUDED.occurred_at, quantity = EXCLUDED.quantity, cost = EXCLUDED.cost""",
            events.map { arrayOf<Any>(it.requestId, it.endpointId, Timestamp.from(it.occurredAt), it.quantity, it.unit, it.cost) },
        )
        return events.size
    }

    /**
     * Custo quase na hora: enquanto houver um video acabado ha menos de 2 horas sem custo, pergunta ao fal de 2 em 2 minutos.
     * Sem videos a espera nao faz nenhum pedido. Devolve quantos custos chegaram.
     */
    @Scheduled(fixedDelay = 120_000, initialDelay = 90_000)
    fun catchUp(): Int = try {
        val waiting = jdbc.sql(
            """SELECT EXISTS (SELECT 1 FROM generation_jobs j WHERE j.provider = 'fal' AND j.status IN ('SUCCEEDED', 'FAILED') AND j.provider_job_id IS NOT NULL
                 AND j.updated_at >= now() - interval '2 hours' AND NOT EXISTS (SELECT 1 FROM provider_costs c WHERE c.request_id = ${ProviderRequest.OF_JOB}))""",
        ).query { rs, _ -> rs.getBoolean(1) }.single()
        if (waiting) syncCosts() else 0
    } catch (e: Exception) {
        log.error("event=fal_catch_up_failed", e)
        0
    }

    /** Devolve a chave do alerta emitido (para testes). */
    fun check(): String? {
        val v = view()
        if (v.error == FalReadError.NO_KEY) return null // sem fal ligado (dev): nada a vigiar
        if (v.checkedAt == null || v.checkedAt.isBefore(Instant.now().minus(BLIND))) {
            val why = if (v.error == FalReadError.NO_PERMISSION) "A chave do fal não tem permissão para ver a faturação." else "O fal não respondeu nas últimas 3 horas."
            return "fal_balance_unreadable".takeIf { alerts.raise(it, "Não consigo ler o saldo do fal", "$why Sem isto não há aviso antes de o saldo acabar.", 24 * 60) }
        }
        val balance = v.balance ?: return null
        val left = v.videosLeft.minOfOrNull { it.videos } ?: 0
        val days = v.daysLeft?.let { " Ao ritmo dos últimos 7 dias, dura cerca de %.1f dias.".format(Locale.ROOT, it) } ?: ""
        val body = "Restam %.2f USD no fal: dá para %d vídeo(s) do tipo mais caro.%s Carregue em fal.ai > Billing. Sem saldo, os vídeos dos clientes falham.".format(Locale.ROOT, balance, left, days)
        return when (v.level) {
            BalanceLevel.CRITICAL -> "fal_balance_critical".takeIf { alerts.raise(it, "Saldo do fal CRÍTICO: %.2f USD".format(Locale.ROOT, balance), body, 6 * 60) }
            BalanceLevel.WARN -> "fal_balance_low".takeIf { alerts.raise(it, "Saldo do fal a acabar: %.2f USD".format(Locale.ROOT, balance), body, 24 * 60) }
            else -> null
        }
    }

    fun view(): FalAccountView {
        val row = jdbc.sql("SELECT balance, currency, checked_at FROM provider_balances WHERE provider = 'fal' ORDER BY checked_at DESC LIMIT 1")
            .query { rs, _ -> Triple(rs.getDouble(1), rs.getString(2), rs.getTimestamp(3).toInstant()) }.optional().orElse(null)
        val perDay = jdbc.sql("SELECT coalesce(sum(cost), 0) / 7 FROM provider_costs WHERE provider = 'fal' AND occurred_at >= now() - interval '7 days'")
            .query { rs, _ -> rs.getDouble(1) }.single()
        val days = row?.let { if (perDay > 0.0) it.first / perDay else null }
        val left = if (row == null) emptyList() else jdbc.sql("SELECT job_type, coins, est_provider_cost_cents FROM job_prices WHERE active AND est_provider_cost_cents > 0 AND job_type <> 'SCENERY_ADDON' ORDER BY est_provider_cost_cents DESC")
            .query { rs, _ ->
                val cents = rs.getInt(3)
                VideosLeft(rs.getString(1), rs.getInt(2), cents, (row.first.coerceAtLeast(0.0) * props.ops.usdToEur * 100 / cents).toInt())
            }.list()
        val checked = row?.third?.let { db -> confirmedAt?.takeIf { it.isAfter(db) } ?: db }
        return FalAccountView(
            row?.first, row?.second ?: "USD", levelOf(row?.first, days, props.ops.falBalanceWarnUsd, props.ops.falBalanceCriticalUsd),
            checked, lastError, props.ops.falBalanceWarnUsd, props.ops.falBalanceCriticalUsd, perDay, days, props.ops.usdToEur, left,
        )
    }

    companion object {
        private val FRESH = Duration.ofSeconds(60)
        private val BLIND = Duration.ofHours(3)

        /** Conta o valor E o ritmo: 100 USD tambem sao "a acabar" se se gastam 50 por dia. */
        fun levelOf(balance: Double?, daysLeft: Double?, warnAt: Double, criticalAt: Double): BalanceLevel = when {
            balance == null -> BalanceLevel.UNKNOWN
            balance < criticalAt || (daysLeft != null && daysLeft < 1.0) -> BalanceLevel.CRITICAL
            balance < warnAt || (daysLeft != null && daysLeft < 3.0) -> BalanceLevel.WARN
            else -> BalanceLevel.OK
        }
    }
}
