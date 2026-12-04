package com.nicenote.domain.util

import java.math.BigInteger

/**
 * 投资金额与成本计算（technical-design.md §5.5）：
 * 数量以千分之一股为单位，金额以分计算，全程整数运算。
 * 乘法使用 BigInteger 避免 Long 溢出，除法为向下取整。
 */
fun calculateTradeAmountCents(quantityMilli: Long, unitPriceCents: Long): Long {
    require(quantityMilli > 0) { "数量必须大于 0" }
    require(unitPriceCents > 0) { "单价必须大于 0" }
    return BigInteger.valueOf(quantityMilli)
        .multiply(BigInteger.valueOf(unitPriceCents))
        .divide(THOUSAND)
        .longValueExact()
}

/**
 * 移动加权平均法下，卖出数量的成本 = floor(当前持仓成本 × 卖出数量 / 当前持仓数量)。
 * 卖出已实现盈亏 = 卖出金额 − 卖出成本。
 */
fun calculateSoldCostCents(
    costCents: Long,
    soldQuantityMilli: Long,
    heldQuantityMilli: Long,
): Long {
    require(costCents >= 0) { "持仓成本不能为负" }
    require(soldQuantityMilli > 0) { "卖出数量必须大于 0" }
    require(heldQuantityMilli > 0) { "当前持仓数量必须大于 0" }
    require(soldQuantityMilli <= heldQuantityMilli) { "卖出数量不能超过当前持仓" }
    return BigInteger.valueOf(costCents)
        .multiply(BigInteger.valueOf(soldQuantityMilli))
        .divide(BigInteger.valueOf(heldQuantityMilli))
        .longValueExact()
}

private val THOUSAND = BigInteger.valueOf(1_000L)
