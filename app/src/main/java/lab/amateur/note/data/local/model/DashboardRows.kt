package lab.amateur.note.data.local.model

import androidx.room.ColumnInfo
import lab.amateur.note.domain.model.SemanticType

/**
 * 收支汇总查询投影：按语义类型聚合统计区间内的交易组金额。
 */
data class SemanticTotalRow(
    @ColumnInfo(name = "semantic_type") val semanticType: SemanticType,
    @ColumnInfo(name = "total_cents") val totalCents: Long,
)

/**
 * 分类查询投影：按 sub_category_id 聚合统计区间内的收入或支出金额。
 * subCategoryId 为 null 表示未设置分类的记录。
 */
data class SubCategoryTotalRow(
    @ColumnInfo(name = "sub_category_id") val subCategoryId: String?,
    @ColumnInfo(name = "total_cents") val totalCents: Long,
)

/**
 * 账户列表最近一笔时间投影（FR-06.2）：每个有分录的账户取其分录最大发生时间。
 * 没有任何分录的账户不出现在结果中，界面显示“暂无流水”。
 */
data class AccountLastEntryRow(
    @ColumnInfo(name = "account_id") val accountId: String,
    // MAX 为聚合列，Room 按可空读取；按 account_id 分组后实际都有值。
    @ColumnInfo(name = "last_entry_at_epoch") val lastEntryAtEpoch: Long?,
)

/**
 * 投资透视聚合投影：投资账户当前余额合计（快照）+
 * 统计区间内投资账户的转入/转出，以及 INVEST_TRADE 买入/卖出合计。
 * 转入为投资账户 DEBIT，转出为投资账户 CREDIT；买入为 CREDIT，卖出为 DEBIT。
 */
data class InvestmentSummaryRow(
    @ColumnInfo(name = "total_balance_cents") val totalBalanceCents: Long,
    @ColumnInfo(name = "buy_cents") val buyCents: Long,
    @ColumnInfo(name = "sell_cents") val sellCents: Long,
    @ColumnInfo(name = "transfer_in_cents") val transferInCents: Long,
    @ColumnInfo(name = "transfer_out_cents") val transferOutCents: Long,
)
