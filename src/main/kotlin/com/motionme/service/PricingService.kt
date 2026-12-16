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

@Service
class PricingService(private val jdbc: JdbcClient) {

    fun lines(): List<PriceLine> =
        jdbc.sql("SELECT job_type, coins, est_provider_cost_cents FROM job_prices WHERE active ORDER BY job_type")
            .query { rs, _ -> PriceLine(rs.getString(1), rs.getInt(2), rs.getInt(3)) }.list()

    fun quote(type: JobType, withScenery: Boolean): Quote {
        val prices = lines().associate { it.jobType to it.coins }
        val base = prices[type.name] ?: throw NotFoundException("No active price for $type")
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
