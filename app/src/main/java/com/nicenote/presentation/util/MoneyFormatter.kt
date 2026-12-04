package com.nicenote.presentation.util

import java.math.BigDecimal

/**
 * 将“分”格式化为两位小数的展示文本。
 * 使用 BigDecimal 精确换算，全程不涉及 Float/Double；金额计算仍以 Long 分为单位。
 */
fun formatCents(cents: Long): String =
    BigDecimal.valueOf(cents, 2).toPlainString()

/**
 * 将千分之一股格式化为可编辑文本：去尾零，例如 1500 -> "1.5"、1000 -> "1"。
 */
fun formatQuantityMilli(quantityMilli: Long): String =
    BigDecimal.valueOf(quantityMilli, 3).stripTrailingZeros().toPlainString()
