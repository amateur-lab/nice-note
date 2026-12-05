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
 * 账户间转账（TRANSFER）：转出账户 CREDIT、转入账户 DEBIT，两条分录同事务写入。
 * 信用卡账户不允许参与转账；余额是否充足由 TransactionManager 的原子 SQL 最终保证。
 */
class RecordTransferUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        fromAccountId: String,
        toAccountId: String,
        amountCents: Long,
        note: String,
        occurredAtEpoch: Long,
    ) {
        require(amountCents > 0) { "转账金额必须大于 0" }
        require(fromAccountId != toAccountId) { "转出账户与转入账户不能相同" }

        val generated = TransferGroupIdGenerator.generate(occurredAtEpoch)

        transactionRepository.recordGroup(
            group = TransferGroup(
                id = generated.id,
                timestampText = generated.timestampText,
                occurredAtEpoch = occurredAtEpoch,
                semanticType = SemanticType.TRANSFER,
                category = Category.TRANSFER,
                subCategoryId = null,
                projectId = null,
                note = note.trim(),
                linkedGroupId = null,
            ),
            entries = listOf(
                LedgerEntryDraft(
                    accountId = fromAccountId,
                    direction = EntryDirection.CREDIT,
                    amountCents = amountCents,
                ),
                LedgerEntryDraft(
                    accountId = toAccountId,
                    direction = EntryDirection.DEBIT,
                    amountCents = amountCents,
                ),
            ),
        )
    }
}
