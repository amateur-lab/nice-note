package com.nicenote.domain.model

/**
 * 修改/删除交易组所需的完整记录信息。
 * accountId 为收支账户、还款付款账户或转出账户；targetAccountId 为信用卡还款的信用卡
 * 或转账/投资划转的转入账户。投资交易额外带回标的、方向、数量与单价。
 */
data class RecordDetail(
    val groupId: String,
    val timestampText: String,
    val occurredAtEpoch: Long,
    val semanticType: SemanticType,
    val subCategoryId: String?,
    val projectId: String?,
    val linkedGroupId: String?,
    val note: String,
    val amountCents: Long,
    val accountId: String,
    val targetAccountId: String?,
    val tradeSymbol: String? = null,
    val tradeSide: TradeSide? = null,
    val quantityMilli: Long? = null,
    val unitPriceCents: Long? = null,
)
