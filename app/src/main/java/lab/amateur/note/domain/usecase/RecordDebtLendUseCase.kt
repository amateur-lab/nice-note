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
 * 借出（DEBT_LEND）：出款账户减少，创建“我借出”债务。
 * 账户类型限制（仅借记卡/现金）与余额校验由 TransactionManager 事务内兜底。
 */
class RecordDebtLendUseCase @Inject constructor(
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
        require(amountCents > 0) { "借出金额必须大于 0" }
        require(counterpartyName.isNotBlank()) { "请输入往来对象" }
        require(dueDateEpoch > 0) { "请选择约定还款日" }

        val generated = TransferGroupIdGenerator.generate(occurredAtEpoch)

        transactionRepository.recordGroup(
            group = TransferGroup(
                id = generated.id,
                timestampText = generated.timestampText,
                occurredAtEpoch = occurredAtEpoch,
                semanticType = SemanticType.DEBT_LEND,
                category = Category.DEBT_LEND,
                subCategoryId = null,
                projectId = null,
                note = note.trim(),
                linkedGroupId = null,
            ),
            entries = listOf(
                LedgerEntryDraft(
                    accountId = accountId,
                    direction = EntryDirection.CREDIT,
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
