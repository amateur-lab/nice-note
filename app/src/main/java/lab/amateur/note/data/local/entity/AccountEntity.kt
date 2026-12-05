package lab.amateur.note.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.model.AccountType

/**
 * accounts 表（technical-design.md §3.2）。
 * 信用卡账户的 balanceCents 存当前欠款；剩余额度不落库，由“额度 − 欠款”推导。
 */
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val type: AccountType,
    val name: String,
    @ColumnInfo(name = "balance_cents") val balanceCents: Long,
    @ColumnInfo(name = "credit_limit_cents") val creditLimitCents: Long?,
    @ColumnInfo(name = "billing_day") val billingDay: Int?,
    @ColumnInfo(name = "due_day") val dueDay: Int?,
    val enabled: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

fun AccountEntity.toDomain(): Account = Account(
    id = id,
    type = type,
    name = name,
    balanceCents = balanceCents,
    creditLimitCents = creditLimitCents,
    billingDay = billingDay,
    dueDay = dueDay,
    enabled = enabled,
    createdAt = createdAt,
)

fun Account.toEntity(): AccountEntity = AccountEntity(
    id = id,
    type = type,
    name = name,
    balanceCents = balanceCents,
    creditLimitCents = creditLimitCents,
    billingDay = billingDay,
    dueDay = dueDay,
    enabled = enabled,
    createdAt = createdAt,
)
