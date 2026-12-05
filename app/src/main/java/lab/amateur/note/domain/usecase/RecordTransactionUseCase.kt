package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.LedgerEntryDraft
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.TransferGroup
import lab.amateur.note.domain.repository.TransactionRepository
import lab.amateur.note.domain.util.TransferGroupIdGenerator
import javax.inject.Inject

/**
 * 基础记账（收入/支出）：生成交易组与单条分录，经 TransactionRepository 在事务内写入。
 */
class RecordTransactionUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        semanticType: SemanticType,
        accountId: String,
        amountCents: Long,
        subCategoryId: String?,
        projectId: String?,
        note: String,
        occurredAtEpoch: Long,
    ) {
        require(semanticType == SemanticType.EXPENSE || semanticType == SemanticType.INCOME) {
            "当前仅支持收入与支出记账"
        }
        require(amountCents > 0) { "金额必须大于 0" }

        val generated = TransferGroupIdGenerator.generate(occurredAtEpoch)
        val category = when (semanticType) {
            SemanticType.EXPENSE -> Category.EXPENSE
            else -> Category.INCOME
        }
        val direction = if (semanticType == SemanticType.EXPENSE) {
            EntryDirection.CREDIT
        } else {
            EntryDirection.DEBIT
        }

        transactionRepository.recordGroup(
            group = TransferGroup(
                id = generated.id,
                timestampText = generated.timestampText,
                occurredAtEpoch = occurredAtEpoch,
                semanticType = semanticType,
                category = category,
                subCategoryId = subCategoryId,
                projectId = projectId,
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
