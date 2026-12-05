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
 * 还款（DEBT_REPAY）：付款账户减少，冲减指定“我借入”债务的已结清金额。
 * 与信用卡还款 CREDIT_CARD_REPAY 严格区分（BR-13）。
 */
class RecordDebtRepayUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        accountId: String,
        debtIssueGroupId: String,
        amountCents: Long,
        note: String,
        occurredAtEpoch: Long,
    ) {
        require(amountCents > 0) { "还款金额必须大于 0" }
        require(debtIssueGroupId.isNotBlank()) { "请选择要冲减的债务" }

        val generated = TransferGroupIdGenerator.generate(occurredAtEpoch)

        transactionRepository.recordGroup(
            group = TransferGroup(
                id = generated.id,
                timestampText = generated.timestampText,
                occurredAtEpoch = occurredAtEpoch,
                semanticType = SemanticType.DEBT_REPAY,
                category = Category.DEBT_REPAY,
                subCategoryId = null,
                projectId = null,
                note = note.trim(),
                linkedGroupId = debtIssueGroupId,
            ),
            entries = listOf(
                LedgerEntryDraft(
                    accountId = accountId,
                    direction = EntryDirection.CREDIT,
                    amountCents = amountCents,
                ),
            ),
        )
    }
}
