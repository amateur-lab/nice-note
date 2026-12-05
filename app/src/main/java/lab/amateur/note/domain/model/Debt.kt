package lab.amateur.note.domain.model

/**
 * 往来对象（technical-design.md §2.4）。
 * 借出/借入时按名称查找，不存在则在同一事务内自动创建。
 */
data class Counterparty(
    val id: String,
    val name: String,
    val note: String,
)

/** 债务方向：LEND 我借出（应收），BORROW 我借入（应还）。 */
enum class DebtDirection {
    LEND,
    BORROW,
}

/** 债务状态：未结清 / 已结清。 */
enum class DebtStatus {
    OPEN,
    SETTLED,
}

/**
 * 债务记录（technical-design.md §2.4）。
 * issueGroupId 指向生成该债务的借出/借入交易组；
 * 收款/还款交易组通过 linked_group_id 反向关联到这里。
 */
data class Debt(
    val id: String,
    val counterpartyId: String,
    val direction: DebtDirection,
    val principalCents: Long,
    val settledCents: Long,
    val dueDateEpoch: Long?,
    val issueGroupId: String,
    val status: DebtStatus,
    val note: String,
) {
    val remainingCents: Long get() = (principalCents - settledCents).coerceAtLeast(0L)
}

/**
 * 债务下拉选项 / 记录详情展示模型：债务本身 + 往来对象名称。
 * 未结清列表只包含 OPEN 债务；编辑已结清记录时也可携带对应债务快照。
 */
data class DebtItem(
    val debtId: String,
    val issueGroupId: String,
    val counterpartyId: String,
    val counterpartyName: String,
    val direction: DebtDirection,
    val principalCents: Long,
    val settledCents: Long,
    val dueDateEpoch: Long?,
    val status: DebtStatus,
) {
    val remainingCents: Long get() = (principalCents - settledCents).coerceAtLeast(0L)
}

/**
 * 借出/借入时由表单提供的债务信息。往来对象按名称解析，
 * 在 TransactionManager 的事务内查重或创建。
 */
data class DebtInput(
    val counterpartyName: String,
    val dueDateEpoch: Long,
)

/** 账户透视债务汇总（FR-06）：未结清应收/应还合计与笔数。 */
data class DebtSummary(
    val receivableCents: Long = 0L,
    val payableCents: Long = 0L,
    val receivableCount: Int = 0,
    val payableCount: Int = 0,
)
