package lab.amateur.note.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import lab.amateur.note.domain.model.Debt
import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.model.DebtItem
import lab.amateur.note.domain.model.DebtStatus

/**
 * debts 表（technical-design.md §2.4 / §3.2）。
 * issue_group_id 唯一：一笔借出/借入交易组只生成一条债务。
 * 收款/还款通过 transfer_groups.linked_group_id = issue_group_id 关联本表。
 */
@Entity(
    tableName = "debts",
    foreignKeys = [
        ForeignKey(
            entity = CounterpartyEntity::class,
            parentColumns = ["id"],
            childColumns = ["counterparty_id"],
        ),
    ],
    indices = [
        Index(value = ["counterparty_id"], name = "idx_debt_counterparty"),
        Index(value = ["issue_group_id"], name = "idx_debt_issue_group", unique = true),
        Index(value = ["status", "due_date_epoch"], name = "idx_debt_status_due"),
    ],
)
data class DebtEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "counterparty_id") val counterpartyId: String,
    val direction: DebtDirection,
    @ColumnInfo(name = "principal_cents") val principalCents: Long,
    @ColumnInfo(name = "settled_cents", defaultValue = "0") val settledCents: Long,
    @ColumnInfo(name = "due_date_epoch") val dueDateEpoch: Long?,
    @ColumnInfo(name = "issue_group_id") val issueGroupId: String,
    val status: DebtStatus,
    @ColumnInfo(defaultValue = "''") val note: String,
)

fun DebtEntity.toDomain(): Debt = Debt(
    id = id,
    counterpartyId = counterpartyId,
    direction = direction,
    principalCents = principalCents,
    settledCents = settledCents,
    dueDateEpoch = dueDateEpoch,
    issueGroupId = issueGroupId,
    status = status,
    note = note,
)

fun DebtEntity.toItem(counterpartyName: String): DebtItem = DebtItem(
    debtId = id,
    issueGroupId = issueGroupId,
    counterpartyId = counterpartyId,
    counterpartyName = counterpartyName,
    direction = direction,
    principalCents = principalCents,
    settledCents = settledCents,
    dueDateEpoch = dueDateEpoch,
    status = status,
)
