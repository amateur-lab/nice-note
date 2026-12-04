package com.nicenote.domain.model

/**
 * 主界面“最近记录”展示模型：按交易组聚合，amountCents 取组内分录金额。
 */
data class RecentRecord(
    val id: String,
    val semanticType: SemanticType,
    val category: Category,
    val subCategoryId: String?,
    val note: String,
    val occurredAtEpoch: Long,
    val amountCents: Long,
    val accountNames: List<String>,
    val tradeSymbol: String? = null,
)
