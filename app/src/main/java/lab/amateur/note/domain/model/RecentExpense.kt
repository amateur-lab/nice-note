package lab.amateur.note.domain.model

/**
 * 退款/报销可关联的最近支出记录（FR-01 退款行）。
 * 仅用于表单下拉展示，不参与余额或统计计算。
 */
data class RecentExpense(
    val groupId: String,
    val occurredAtEpoch: Long,
    val amountCents: Long,
    val note: String,
    val accountNames: List<String>,
)
