package com.nicenote.domain.model

/**
 * 账户透视页聚合数据（FR-06）：
 * 账户列表 + 月度收支汇总 + 月度支出类别占比。
 * 所有金额仍以“分”为单位，UI 层负责格式化。
 */
data class DashboardData(
    val monthStartEpoch: Long,
    val accounts: List<Account>,
    val monthlySummary: MonthlySummary,
    val categoryExpenses: List<CategoryExpense>,
    /** 投资持仓市值合计；与投资账户现金余额相加才是投资资产。 */
    val investmentMarketValueCents: Long = 0L,
)

/**
 * 月度收支汇总。expenseCents 已按 BR-07 以退款冲减（退款记为负支出）。
 * 结余 = 收入 - 支出（支出为冲减后的净支出）。
 */
data class MonthlySummary(
    val incomeCents: Long,
    val expenseCents: Long,
) {
    val balanceCents: Long get() = incomeCents - expenseCents
}

/**
 * 月度支出类别聚合项。subCategoryId 为 null 表示未设置类型的支出。
 */
data class CategoryExpense(
    val subCategoryId: String?,
    val amountCents: Long,
)
