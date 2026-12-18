package com.motionme

import com.motionme.config.AppProperties
import com.motionme.service.PricingService
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import kotlin.math.ceil
import kotlin.test.assertTrue

/**
 * O custo estimado da troca de pessoa tem de cobrir o preco MEDIDO no fal (18/12/2026, PixVerse Swap 720p):
 * 0,05 US$ por segundo de saida, linear, EUR/USD 0,93. Sobe o limite de duracao sem rever o custo => este teste falha.
 */
class SwapCostTest : IntegrationTestBase() {
    @Autowired lateinit var pricing: PricingService
    @Autowired lateinit var props: AppProperties

    private val swapUsdPerSecond = 0.05
    private val eurPerUsd = 0.93

    @Test
    fun `the swap cost estimate covers the longest allowed video at the measured fal price`() {
        val line = pricing.lines().single { it.jobType == "PERSON_SWAP" }
        val worstCaseCents = ceil(props.pricing.maxVideoSeconds * swapUsdPerSecond * eurPerUsd * 100).toInt()
        assertTrue(
            line.estProviderCostCents >= worstCaseCents,
            "custo estimado ${line.estProviderCostCents}c < ${worstCaseCents}c (${props.pricing.maxVideoSeconds} s a ${swapUsdPerSecond} US\$/s)",
        )
    }

    @Test
    fun `the swap price keeps the minimum margin at the worst coin package`() {
        val p = props.pricing
        val line = pricing.lines().single { it.jobType == "PERSON_SWAP" }
        val centsPerCoin = pricing.worstNetCentsPerCoin(p.vatRate, p.gatewayFeePct, p.gatewayFeeFixedCents)
        assertTrue(line.coins * centsPerCoin >= line.estProviderCostCents * p.minMargin, "margem abaixo de ${p.minMargin}x")
    }
}
