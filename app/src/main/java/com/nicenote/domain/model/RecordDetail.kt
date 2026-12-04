package com.nicenote.domain.model

/**
 * 修改/删除交易组所需的完整记录信息。
 * accountId 为收支账户或还款的付款账户；targetAccountId 仅信用卡还款使用。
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
)
