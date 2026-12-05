package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.LedgerEntryDraft
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.TradeSide
import lab.amateur.note.domain.model.TransferGroup
import lab.amateur.note.domain.repository.TransactionRepository
import lab.amateur.note.domain.util.TransferGroupIdGenerator
import javax.inject.Inject

/**
 * 投资交易（INVEST_TRADE）：只记录投资账户的现金流进出。
 * - 买入：投资账户 CREDIT，现金减少；
 * - 卖出：投资账户 DEBIT，现金增加。
 * 不维护标的、数量、成本或盈亏；修改/删除走通用交易组回滚逻辑。
 */
class RecordInvestmentTradeUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        accountId: String,
        side: TradeSide,
        amountCents: Long,
        note: String,
        occurredAtEpoch: Long,
    ) {
        require(amountCents > 0) { "金额必须大于 0" }

        val generated = TransferGroupIdGenerator.generate(occurredAtEpoch)
        val direction = if (side == TradeSide.BUY) {
            EntryDirection.CREDIT
        } else {
            EntryDirection.DEBIT
        }

        transactionRepository.recordGroup(
            group = TransferGroup(
                id = generated.id,
                timestampText = generated.timestampText,
                occurredAtEpoch = occurredAtEpoch,
                semanticType = SemanticType.INVEST_TRADE,
                category = Category.INVEST_TRADE,
                subCategoryId = null,
                projectId = null,
                note = note.trim(),
                linkedGroupId = null,
            ),
            entries = listOf(
                LedgerEntryDraft(
                    accountId = accountId,
                    direction = direction,
                    amountCents = amountCents,
                ),
            ),
        )
    }
}
