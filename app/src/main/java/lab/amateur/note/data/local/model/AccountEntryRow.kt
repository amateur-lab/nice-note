package lab.amateur.note.data.local.model

import androidx.room.ColumnInfo
import lab.amateur.note.domain.model.AccountLedgerEntry
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.SemanticType

/**
 * 单账户流水查询投影：分录 + 交易组语义/备注 + 分类名称。
 */
data class AccountEntryRow(
    @ColumnInfo(name = "entry_id") val entryId: String,
    @ColumnInfo(name = "group_id") val groupId: String,
    @ColumnInfo(name = "semantic_type") val semanticType: SemanticType,
    val direction: EntryDirection,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    @ColumnInfo(name = "balance_after_cents") val balanceAfterCents: Long,
    @ColumnInfo(name = "occurred_at_epoch") val occurredAtEpoch: Long,
    val note: String,
    @ColumnInfo(name = "sub_category_id") val subCategoryId: String?,
    @ColumnInfo(name = "sub_category_name") val subCategoryName: String?,
)

fun AccountEntryRow.toDomainAccountEntry(): AccountLedgerEntry = AccountLedgerEntry(
    entryId = entryId,
    groupId = groupId,
    semanticType = semanticType,
    direction = direction,
    amountCents = amountCents,
    balanceAfterCents = balanceAfterCents,
    occurredAtEpoch = occurredAtEpoch,
    note = note,
    subCategoryId = subCategoryId,
    subCategoryName = subCategoryName,
)
