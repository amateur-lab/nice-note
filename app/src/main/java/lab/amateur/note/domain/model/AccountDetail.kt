package lab.amateur.note.domain.model

/**
 * 账户详情页数据：账户快照 + 该账户全部分录（按时间倒序）。
 */
data class AccountDetail(
    val account: Account,
    val entries: List<AccountLedgerEntry>,
)

/**
 * 单账户流水条目。balanceAfterCents 为该分录写入后的账户余额
 * （信用卡为当前欠款）；余额调整分录保存的是逻辑目标余额。
 * subCategoryName 为分类当前名称，分类改名后历史同步展示新名。
 */
data class AccountLedgerEntry(
    val entryId: String,
    val groupId: String,
    val semanticType: SemanticType,
    val direction: EntryDirection,
    val amountCents: Long,
    val balanceAfterCents: Long,
    val occurredAtEpoch: Long,
    val note: String,
    val subCategoryId: String?,
    val subCategoryName: String?,
)
