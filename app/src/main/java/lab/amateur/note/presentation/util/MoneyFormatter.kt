package lab.amateur.note.presentation.util

import java.math.BigDecimal

/**
 * 将“分”格式化为两位小数的展示文本。
 * 使用 BigDecimal 精确换算，全程不涉及 Float/Double；金额计算仍以 Long 分为单位。
 */
fun formatCents(cents: Long): String =
    BigDecimal.valueOf(cents, 2).toPlainString()
