package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.DebtInput
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.LedgerEntryDraft
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.TransferGroup
import lab.amateur.note.domain.repository.TransactionRepository
import lab.amateur.note.domain.util.TransferGroupIdGenerator
import javax.inject.Inject

/**
 * 借入（DEBT_BORROW）：收款账户增加，创建“我借入”债务。
 */
class RecordDebtBorrowUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        accountId: String,
        counterpartyName: String,
        dueDateEpoch: Long,
        amountCents: Long,
        note: String,
        occurredAtEpoch: Long,
    ) {
        require(amountCents > 0) { "借入金额必须大于 0" }
        require(counterpartyName.isNotBlank()) { "请输入往来对象" }
        require(dueDateEpoch > 0) { "请选择约定还款日" }

        val generated = TransferGroupIdGenerator.generate(occurredAtEpoch)

        transactionRepository.recordGroup(
            group = TransferGroup(
                id = generated.id,
                timestampText = generated.timestampText,
                occurredAtEpoch = occurredAtEpoch,
                semanticType = SemanticType.DEBT_BORROW,
                category = Category.DEBT_BORROW,
                subCategoryId = null,
                projectId = null,
                note = note.trim(),
                linkedGroupId = null,
            ),
            entries = listOf(
                LedgerEntryDraft(
                    accountId = accountId,
                    direction = EntryDirection.DEBIT,
                    amountCents = amountCents,
                ),
            ),
            debtInput = DebtInput(
                counterpartyName = counterpartyName.trim(),
                dueDateEpoch = dueDateEpoch,
            ),
        )
    }
}
