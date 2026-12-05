package lab.amateur.note.data.local.model

import androidx.room.ColumnInfo
import lab.amateur.note.domain.model.DebtDirection

/**
 * 未结清债务下拉查询投影：债务 + 往来对象名称。
 */
data class OpenDebtRow(
    val id: String,
    @ColumnInfo(name = "issue_group_id") val issueGroupId: String,
    @ColumnInfo(name = "counterparty_id") val counterpartyId: String,
    @ColumnInfo(name = "counterparty_name") val counterpartyName: String,
    val direction: DebtDirection,
    @ColumnInfo(name = "principal_cents") val principalCents: Long,
    @ColumnInfo(name = "settled_cents") val settledCents: Long,
    @ColumnInfo(name = "due_date_epoch") val dueDateEpoch: Long?,
)

/**
 * 账户透视债务汇总投影：按 LEND/BORROW 聚合未结清余额与笔数。
 */
data class DebtTotalsRow(
    val direction: DebtDirection,
    @ColumnInfo(name = "total_cents") val totalCents: Long,
    @ColumnInfo(name = "debt_count") val debtCount: Int,
)
