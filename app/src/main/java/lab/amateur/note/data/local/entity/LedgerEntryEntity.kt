package lab.amateur.note.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import lab.amateur.note.domain.model.EntryDirection

/**
 * ledger_entries 表（technical-design.md §3.2）。
 * 交易组删除时分录级联删除。
 */
@Entity(
    tableName = "ledger_entries",
    foreignKeys = [
        ForeignKey(
            entity = TransferGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["group_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
        ),
    ],
    indices = [
        Index(value = ["group_id"], name = "idx_entry_group"),
        Index(value = ["account_id", "occurred_at_epoch"], name = "idx_entry_account_time"),
    ],
)
data class LedgerEntryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "group_id") val groupId: String,
    @ColumnInfo(name = "account_id") val accountId: String,
    val direction: EntryDirection,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    @ColumnInfo(name = "balance_after_cents") val balanceAfterCents: Long,
    @ColumnInfo(name = "occurred_at_epoch") val occurredAtEpoch: Long,
)
