package com.motionme.service

import com.motionme.config.AppProperties
import com.motionme.domain.JobType
import com.motionme.exception.NotFoundException
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service

data class PriceLine(val jobType: String, val coins: Int, val estProviderCostCents: Int)
data class Quote(val totalCoins: Int, val breakdown: Map<String, Int>)

/**
 * "No video do trend" tem DUAS linhas de preco, porque o fornecedor cobra por segundo (V40): ate [SHORT_SECONDS] s paga
 * CHARACTER_REPLACE; acima disso paga CHARACTER_REPLACE_LONG. Duracao desconhecida = a mais cara (nunca abaixo da margem).
 */
object PersonPickPrice {
    const val SHORT_SECONDS = 8
    const val LONG = "CHARACTER_REPLACE_LONG"

    fun line(durationSeconds: Int?): String =
        if (durationSeconds != null && durationSeconds <= SHORT_SECONDS) JobType.CHARACTER_REPLACE.name else LONG

    /** A mesma regra em SQL, para somar custos: a linha de preco do job `j` (tabela generation_jobs). */
    const val SQL_LINE_OF_JOB =
        "CASE WHEN j.job_type = 'CHARACTER_REPLACE' AND coalesce((SELECT t.duration_seconds FROM templates t WHERE t.id = j.template_id), 99) > $SHORT_SECONDS " +
            "THEN '$LONG' ELSE j.job_type END"
}

@Service
class PricingService(private val jdbc: JdbcClient) {

    fun lines(): List<PriceLine> =
        jdbc.sql("SELECT job_type, coins, est_provider_cost_cents FROM job_prices WHERE active ORDER BY job_type")
            .query { rs, _ -> PriceLine(rs.getString(1), rs.getInt(2), rs.getInt(3)) }.list()

    /** [durationSeconds] = duracao do trend; so conta para o CHARACTER_REPLACE (ver [PersonPickPrice]). */
    fun quote(type: JobType, withScenery: Boolean, durationSeconds: Int? = null): Quote {
        val prices = lines().associate { it.jobType to it.coins }
        val line = if (type == JobType.CHARACTER_REPLACE) PersonPickPrice.line(durationSeconds) else type.name
        val base = prices[line] ?: throw NotFoundException("No active price for $type")
        val breakdown = linkedMapOf(type.name to base)
        if (withScenery) {
            breakdown["SCENERY_ADDON"] = prices["SCENERY_ADDON"] ?: throw NotFoundException("No active price for SCENERY_ADDON")
        }
        return Quote(breakdown.values.sum(), breakdown)
    }

    /**
     * Pior caso de RECEITA LIQUIDA por moeda (centimos de EUR): preco do pacote sem IVA, menos taxa do gateway
     * (percentual + fixa por compra), dividido pelas moedas. O IVA e do Estado e a taxa e do Stripe: nenhum dos dois
     * e receita nossa, entao a margem tem de ser medida depois deles.
     */
    fun worstNetCentsPerCoin(vatRate: Double, feePct: Double, feeFixedCents: Int): Double =
        jdbc.sql("SELECT price_cents, coins FROM coin_packages WHERE active")
            .query { rs, _ ->
                val gross = rs.getInt(1).toDouble()
                (gross / (1 + vatRate) - (gross * feePct + feeFixedCents)) / rs.getInt(2)
            }.list().minOrNull() ?: throw IllegalStateException("No active coin package")
}

/**
 * Custo e restricao de design: o app nao sobe se algum preco em moedas, no pior caso (pacote com
 * maior desconto), nao cobrir custo estimado do provedor * margem minima.
 */
@Component
class PricingGuard(
    private val pricing: PricingService,
    private val props: AppProperties,
) : ApplicationRunner {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun run(args: ApplicationArguments) {
        val p = props.pricing
        val centsPerCoin = pricing.worstNetCentsPerCoin(p.vatRate, p.gatewayFeePct, p.gatewayFeeFixedCents)
        val bad = pricing.lines().filter { it.coins * centsPerCoin < it.estProviderCostCents * props.pricing.minMargin }
        check(bad.isEmpty()) {
            "Pricing below minimum margin ${props.pricing.minMargin}x at worst-case coin value " +
                "${"%.2f".format(centsPerCoin)}c (net of VAT and gateway fees): ${bad.map { it.jobType }}"
        }
        log.info("PricingGuard ok: worst-case NET coin value {} cents, min margin {}x", "%.2f".format(centsPerCoin), props.pricing.minMargin)
    }
}
