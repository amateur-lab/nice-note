package lab.amateur.note.data.local.model

import androidx.room.ColumnInfo

/**
 * 退款/报销表单“关联原支出”下拉投影：每个支出交易组一行。
 * amountCents 取组内分录金额，accountNames 为分录涉及账户名称（逗号分隔）。
 */
data class RecentExpenseRow(
    @ColumnInfo(name = "group_id") val groupId: String,
    @ColumnInfo(name = "occurred_at_epoch") val occurredAtEpoch: Long,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    val note: String,
    @ColumnInfo(name = "account_names") val accountNames: String,
)
