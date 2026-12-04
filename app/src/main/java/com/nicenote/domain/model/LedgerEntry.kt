package com.nicenote.domain.model

/**
 * 分录方向（technical-design.md §2.3）：
 * DEBIT 表示资产增加或负债减少；CREDIT 表示资产减少或负债增加。
 */
enum class EntryDirection {
    DEBIT,
    CREDIT,
}

/**
 * 待写入的分录草稿。
 * 余额快照 balanceAfterCents 由 TransactionManager 在事务内补全，写入方不提供。
 */
data class LedgerEntryDraft(
    val accountId: String,
    val direction: EntryDirection,
    val amountCents: Long,
)
