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
 * 退款/报销（REFUND）：生成单条 DEBIT 分录。
 * - 借记卡/现金：余额增加；
 * - 信用卡：欠款减少、剩余额度恢复（退款可能原路退回信用卡）。
 * 可选关联原支出交易组，仅把 id 存入 linkedGroupId；统计时按负支出冲减（BR-07）。
 * 入账账户类型（借记卡/现金/信用卡，不含投资账户）由 TransactionManager 在事务内校验。
 */
class RecordRefundUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        accountId: String,
        amountCents: Long,
        note: String,
        occurredAtEpoch: Long,
        linkedExpenseGroupId: String? = null,
    ) {
        require(amountCents > 0) { "退款/报销金额必须大于 0" }

        val generated = TransferGroupIdGenerator.generate(occurredAtEpoch)

        transactionRepository.recordGroup(
            group = TransferGroup(
                id = generated.id,
                timestampText = generated.timestampText,
                occurredAtEpoch = occurredAtEpoch,
                semanticType = SemanticType.REFUND,
                category = Category.REFUND,
                subCategoryId = null,
                projectId = null,
                note = note.trim(),
                linkedGroupId = linkedExpenseGroupId?.trim()?.takeIf { it.isNotEmpty() },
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
