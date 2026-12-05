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
 * 收款（DEBT_RECEIVE）：收款账户增加，冲减指定“我借出”债务的已结清金额。
 * linkedGroupId 指向债务的 issue_group_id（借出交易组）。
 */
class RecordDebtReceiveUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        accountId: String,
        debtIssueGroupId: String,
        amountCents: Long,
        note: String,
        occurredAtEpoch: Long,
    ) {
        require(amountCents > 0) { "收款金额必须大于 0" }
        require(debtIssueGroupId.isNotBlank()) { "请选择要冲减的债务" }

        val generated = TransferGroupIdGenerator.generate(occurredAtEpoch)

        transactionRepository.recordGroup(
            group = TransferGroup(
                id = generated.id,
                timestampText = generated.timestampText,
                occurredAtEpoch = occurredAtEpoch,
                semanticType = SemanticType.DEBT_RECEIVE,
                category = Category.DEBT_RECEIVE,
                subCategoryId = null,
                projectId = null,
                note = note.trim(),
                linkedGroupId = debtIssueGroupId,
            ),
            entries = listOf(
                LedgerEntryDraft(
                    accountId = accountId,
                    direction = EntryDirection.DEBIT,
                    amountCents = amountCents,
                ),
            ),
        )
    }
}
