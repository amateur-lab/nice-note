package lab.amateur.note.presentation.util

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 账户流水与主界面共用的增加/流入颜色（深绿）。 */
val AmountIncreaseGreen: Color = Color(0xFF2E7D32)

/**
 * 流水金额统一的正负号文本：增加/流入为 "+"，减少/流出为 "-"。
 * 金额仍以“分”为 Long 计算，[formatCents] 只负责展示。
 */
fun signedAmountText(amountCents: Long, isIncrease: Boolean): String =
    (if (isIncrease) "+" else "-") + formatCents(amountCents)

/**
 * 流水金额颜色：对账户有利的变化（资产增加、欠款减少、现金流入）为深绿，
 * 否则使用主题错误色。调用方负责把贷记卡方向换算成 [isFavorable]。
 */
@Composable
fun ledgerAmountColor(isFavorable: Boolean): Color =
    if (isFavorable) AmountIncreaseGreen else MaterialTheme.colorScheme.error
