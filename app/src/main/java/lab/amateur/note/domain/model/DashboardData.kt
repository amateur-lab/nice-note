package lab.amateur.note.domain.model

/**
 * 账户透视页聚合数据（FR-06）：
 * 账户列表 + 统计区间收支汇总 + 区间收入/支出分类占比 + 投资透视。
 * 账户余额与债务汇总为当前快照；收支与分类跟随收支区间，
 * 投资期间买卖跟随投资透视独立区间，两者互不影响。
 * 所有金额仍以“分”为单位，UI 层负责格式化。
 */
data class DashboardData(
    val accounts: List<Account>,
    /**
     * account_id -> 该账户最近一笔分录时间（FR-06.2）。
     * 无分录的账户不在 Map 中，界面显示“暂无流水”。
     */
    val lastEntryAtEpochByAccountId: Map<String, Long> = emptyMap(),
    val periodSummary: PeriodSummary,
    val expenseCategories: List<CategoryAmount>,
    val incomeCategories: List<CategoryAmount>,
    val investmentSummary: InvestmentSummary = InvestmentSummary(),
    val debtSummary: DebtSummary = DebtSummary(),
) {

    /**
     * 当前资产/负债快照（technical-design.md §6），主界面净资产卡片与账户透视共用：
     * 总资产 = 借记卡 + 现金 + 投资账户现金余额；总负债 = 信用卡欠款 + 未结清应还款。
     * 与统计区间无关，切换收支区间不影响该结果。
     */
    fun assetSnapshot(): AssetSnapshot {
        val totalAssetsCents = accounts
            .filter { it.type != AccountType.CREDIT }
            .sumOf { it.balanceCents }
        val totalLiabilitiesCents = accounts
            .filter { it.type == AccountType.CREDIT }
            .sumOf { it.balanceCents } + debtSummary.payableCents
        return AssetSnapshot(
            totalAssetsCents = totalAssetsCents,
            totalLiabilitiesCents = totalLiabilitiesCents,
        )
    }
}

/** 账户资产快照：净资产 = 总资产 − 总负债。 */
data class AssetSnapshot(
    val totalAssetsCents: Long,
    val totalLiabilitiesCents: Long,
) {
    val netAssetsCents: Long get() = totalAssetsCents - totalLiabilitiesCents
}

/**
 * 投资透视：所有投资账户当前余额合计（快照）+
 * 投资透视独立统计区间内资金面（转入/转出）与交易面（买入/卖出）合计。
 * 转入为投资账户 DEBIT，转出为 CREDIT；买入为 CREDIT，卖出为 DEBIT。
 */
data class InvestmentSummary(
    val totalBalanceCents: Long = 0L,
    val buyCents: Long = 0L,
    val sellCents: Long = 0L,
    val transferInCents: Long = 0L,
    val transferOutCents: Long = 0L,
)

/**
 * 统计区间收支汇总。expenseCents 已按 BR-07 以退款冲减（退款记为负支出）。
 * 结余 = 收入 - 支出（支出为冲减后的净支出）。
 */
data class PeriodSummary(
    val incomeCents: Long,
    val expenseCents: Long,
) {
    val balanceCents: Long get() = incomeCents - expenseCents
}

/**
 * 统计区间内某个分类的金额聚合，收入/支出分类透视共用。
 * subCategoryId 为 null 表示未设置分类的记录。
 */
data class CategoryAmount(
    val subCategoryId: String?,
    val amountCents: Long,
)
