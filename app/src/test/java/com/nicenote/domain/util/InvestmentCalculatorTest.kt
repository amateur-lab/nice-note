package com.nicenote.domain.util

import org.junit.Assert.assertEquals
import org.junit.Test

class InvestmentCalculatorTest {

    @Test
    fun tradeAmount_roundsDownToCent() {
        // 1.5 股 × 10.01 元 = 15.015 元 = 1501.5 分，向下取整 1501 分
        assertEquals(1_501L, calculateTradeAmountCents(1_500L, 1_001L))
    }

    @Test
    fun tradeAmount_exactInteger() {
        assertEquals(1_000L, calculateTradeAmountCents(1_000L, 1_000L))
    }

    @Test
    fun tradeAmount_lessThanOneCent_isZero() {
        assertEquals(0L, calculateTradeAmountCents(1L, 1L))
    }

    @Test
    fun soldCost_usesWeightedAverage() {
        // 成本 35.00，持有 2.5 股，卖出 0.5 股 -> 成本 7.00
        assertEquals(700L, calculateSoldCostCents(3_500L, 500L, 2_500L))
    }

    @Test
    fun soldCost_fullSellEqualsRemainingCost() {
        assertEquals(3_500L, calculateSoldCostCents(3_500L, 2_500L, 2_500L))
    }

    @Test(expected = IllegalArgumentException::class)
    fun soldCost_exceedingHolding_isRejected() {
        calculateSoldCostCents(3_500L, 2_600L, 2_500L)
    }

    @Test
    fun tradeAmount_largeValuesDoNotOverflowViaBigInteger() {
        // 1e9 股 × 1e9 分 = 1e18 / 1000 = 1e15 分，仍在 Long 范围内
        assertEquals(1_000_000_000_000_000L, calculateTradeAmountCents(1_000_000_000L, 1_000_000_000L))
    }
}
