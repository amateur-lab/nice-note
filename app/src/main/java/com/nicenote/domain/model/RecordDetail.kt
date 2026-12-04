package com.nicenote.domain.model

/**
 * 修改/删除交易组所需的完整记录信息。
 * accountId 为收支账户、还款付款账户或转出账户；targetAccountId 为信用卡还款的信用卡
 * 或转账/投资划转的转入账户。投资交易额外带回买卖方向。
 *
 * 借贷记录额外带回关联债务快照：
 * - 借出/借入：linkedDebt 为 issue_group_id = groupId 的债务；
 * - 收款/还款：linkedDebt 为 linkedGroupId 指向的债务（可能已 SETTLED）。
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
    val tradeSide: TradeSide? = null,
    val counterpartyId: String? = null,
    val counterpartyName: String? = null,
    val dueDateEpoch: Long? = null,
    val linkedDebt: DebtItem? = null,
    /** 仅余额调整有值：该笔调整写入后的目标余额（信用卡为调整后欠款）。 */
    val targetBalanceCents: Long? = null,
)
