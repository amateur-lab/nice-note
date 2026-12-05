package lab.amateur.note.domain.model

/**
 * 余额调整输入（technical-design.md §5.6）。
 * targetBalanceCents 为调整后的目标余额：
 * - 借记卡/现金/投资账户：目标余额即 balance_cents；
 * - 信用卡账户：balance_cents 表示当前欠款，目标余额即调整后的欠款。
 * 差额由 TransactionManager 在同一事务内基于回滚后的余额计算，调用方不自行计算。
 */
data class AdjustmentInput(
    val accountId: String,
    val targetBalanceCents: Long,
)
