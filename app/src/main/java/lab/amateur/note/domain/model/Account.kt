package lab.amateur.note.domain.model

/**
 * 账户领域模型（technical-design.md §2.1）。
 * balanceCents：借记卡/现金/投资账户为余额；信用卡账户为当前欠款。
 */
data class Account(
    val id: String,
    val type: AccountType,
    val name: String,
    val balanceCents: Long,
    val creditLimitCents: Long?,
    val billingDay: Int?,
    val dueDay: Int?,
    val enabled: Boolean,
    val createdAt: Long,
)

enum class AccountType {
    BANK_DEBIT,
    CASH,
    CREDIT,
    INVESTMENT,
}
