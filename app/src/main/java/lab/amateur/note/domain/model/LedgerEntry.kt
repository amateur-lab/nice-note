package lab.amateur.note.domain.model

/**
 * 分录方向（technical-design.md §2.3）：
 * DEBIT 表示资产增加或负债减少；CREDIT 表示资产减少或负债增加。
 */
enum class EntryDirection {
    DEBIT,
    CREDIT;

    /**
     * 逆操作方向：DEBIT <-> CREDIT。
     * 修改/删除交易组时用于反向应用分录，恢复账户余额与信用卡欠款。
     */
    fun reversed(): EntryDirection = when (this) {
        DEBIT -> CREDIT
        CREDIT -> DEBIT
    }
}

/**
 * 待写入的分录草稿。
 * 余额快照 balanceAfterCents 由 TransactionManager 在事务内补全，写入方不提供；
 * 余额调整分录保存逻辑目标余额，便于再次编辑时回填。
 */
data class LedgerEntryDraft(
    val accountId: String,
    val direction: EntryDirection,
    val amountCents: Long,
)
