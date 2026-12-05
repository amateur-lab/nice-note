package lab.amateur.note.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import lab.amateur.note.domain.model.Counterparty

/**
 * counterparties 表（technical-design.md §2.4）：借贷往来对象。
 * 名称不设唯一约束：现实中可能存在同名对象，按名称自动创建时复用最早的一条。
 */
@Entity(
    tableName = "counterparties",
    indices = [
        Index(value = ["name"], name = "idx_counterparty_name"),
    ],
)
data class CounterpartyEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(defaultValue = "''") val note: String,
)

fun CounterpartyEntity.toDomain(): Counterparty = Counterparty(
    id = id,
    name = name,
    note = note,
)
