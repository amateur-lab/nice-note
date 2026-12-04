package com.nicenote.presentation.util

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 将用户输入的“元”文本解析为“分”（Long）。
 * 非法输入（空、非数字、负数、超过两位小数、溢出）返回 null；
 * 全程使用 BigDecimal，不经过 Float/Double。
 */
fun parseYuanToCents(text: String): Long? {
    val yuan = text.trim().toBigDecimalOrNull() ?: return null
    if (yuan < BigDecimal.ZERO) return null
    return try {
        yuan.setScale(2, RoundingMode.UNNECESSARY)
            .movePointRight(2)
            .longValueExact()
    } catch (_: ArithmeticException) {
        null
    }
}

/**
 * 将用户输入的“股数”解析为千分之一股（quantityMilli）。
 * 最多三位小数；非法输入、负数或溢出返回 null。
 */
fun parseQuantityToMilli(text: String): Long? {
    val quantity = text.trim().toBigDecimalOrNull() ?: return null
    if (quantity < BigDecimal.ZERO) return null
    return try {
        quantity.setScale(3, RoundingMode.UNNECESSARY)
            .movePointRight(3)
            .longValueExact()
    } catch (_: ArithmeticException) {
        null
    }
}
