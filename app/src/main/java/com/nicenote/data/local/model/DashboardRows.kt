package com.nicenote.data.local.model

import androidx.room.ColumnInfo
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.SemanticType

/**
 * 月度收支汇总查询投影：按语义类型聚合交易组金额。
 */
data class SemanticTotalRow(
    @ColumnInfo(name = "semantic_type") val semanticType: SemanticType,
    @ColumnInfo(name = "total_cents") val totalCents: Long,
)

/**
 * 月度支出类别查询投影：按 sub_category_id 聚合支出金额。
 * subCategoryId 为 null 表示未设置类型的支出。
 */
data class SubCategoryExpenseRow(
    @ColumnInfo(name = "sub_category_id") val subCategoryId: String?,
    @ColumnInfo(name = "total_cents") val totalCents: Long,
)

/**
 * 月度投资账户现金流查询投影：按账户与分录方向聚合 INVEST_TRADE 金额。
 * CREDIT 为买入（现金流出），DEBIT 为卖出（现金流入）。
 */
data class InvestmentFlowRow(
    @ColumnInfo(name = "account_id") val accountId: String,
    val direction: EntryDirection,
    @ColumnInfo(name = "total_cents") val totalCents: Long,
)
