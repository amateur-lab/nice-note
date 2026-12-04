package com.nicenote.data.local.model

import androidx.room.ColumnInfo
import com.nicenote.domain.model.SemanticType

/**
 * 收支汇总查询投影：按语义类型聚合统计区间内的交易组金额。
 */
data class SemanticTotalRow(
    @ColumnInfo(name = "semantic_type") val semanticType: SemanticType,
    @ColumnInfo(name = "total_cents") val totalCents: Long,
)

/**
 * 支出类别查询投影：按 sub_category_id 聚合统计区间内的支出金额。
 * subCategoryId 为 null 表示未设置类型的支出。
 */
data class SubCategoryExpenseRow(
    @ColumnInfo(name = "sub_category_id") val subCategoryId: String?,
    @ColumnInfo(name = "total_cents") val totalCents: Long,
)

/**
 * 投资透视聚合投影：投资账户当前余额合计（快照）+
 * 统计区间内 INVEST_TRADE 买入（CREDIT）/卖出（DEBIT）合计。
 */
data class InvestmentSummaryRow(
    @ColumnInfo(name = "total_balance_cents") val totalBalanceCents: Long,
    @ColumnInfo(name = "buy_cents") val buyCents: Long,
    @ColumnInfo(name = "sell_cents") val sellCents: Long,
)
