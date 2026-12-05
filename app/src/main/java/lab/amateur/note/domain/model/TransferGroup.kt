package lab.amateur.note.domain.model

/**
 * 交易组领域模型（technical-design.md §2.2）：一次完整财务事件。
 * id = 时间文本 + 2 位序号（BR-11）。
 */
data class TransferGroup(
    val id: String,
    val timestampText: String,
    val occurredAtEpoch: Long,
    val semanticType: SemanticType,
    val category: Category,
    val subCategoryId: String?,
    val projectId: String?,
    val note: String,
    val linkedGroupId: String?,
)

/**
 * 语义类型（technical-design.md §2.2）。
 * DEBT_REPAY 与 CREDIT_CARD_REPAY 严格区分：前者冲减债务，后者仅减少信用卡欠款。
 * INVEST_TRANSFER 为历史值：投资划转已合并为 TRANSFER，仅用于读取旧数据；
 * 新转账统一写入 TRANSFER，旧记录编辑保存后自动迁移。
 */
enum class SemanticType {
    INCOME,
    EXPENSE,
    TRANSFER,
    DEBT_LEND,
    DEBT_BORROW,
    DEBT_RECEIVE,
    DEBT_REPAY,
    CREDIT_CARD_REPAY,
    REFUND,
    INVEST_TRANSFER,
    INVEST_TRADE,
    ADJUSTMENT,
}

/**
 * 类别：固定枚举，统计根口径（FR-05）。
 * INVEST_TRANSFER 为历史值，仅用于读取旧数据；新转账统一为 TRANSFER。
 */
enum class Category {
    INCOME,
    EXPENSE,
    TRANSFER,
    DEBT_LEND,
    DEBT_BORROW,
    DEBT_RECEIVE,
    DEBT_REPAY,
    CREDIT_CARD_REPAY,
    REFUND,
    INVEST_TRANSFER,
    INVEST_TRADE,
    ADJUSTMENT,
}
