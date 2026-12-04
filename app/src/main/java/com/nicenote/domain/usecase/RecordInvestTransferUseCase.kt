package com.nicenote.domain.usecase

import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TransferGroup
import com.nicenote.domain.repository.TransactionRepository
import com.nicenote.domain.util.TransferGroupIdGenerator
import javax.inject.Inject

/**
 * 投资划转（INVEST_TRANSFER）：借记卡/现金转出 CREDIT，投资账户现金转入 DEBIT。
 * 总资产不变，不计入收支统计；账户类型校验由 TransactionManager 兜底。
 */
class RecordInvestTransferUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        fromAccountId: String,
        investmentAccountId: String,
        amountCents: Long,
        note: String,
        occurredAtEpoch: Long,
    ) {
        require(amountCents > 0) { "划转金额必须大于 0" }
        require(fromAccountId != investmentAccountId) { "转出账户与投资账户不能相同" }

        val generated = TransferGroupIdGenerator.generate(occurredAtEpoch)

        transactionRepository.recordGroup(
            group = TransferGroup(
                id = generated.id,
                timestampText = generated.timestampText,
                occurredAtEpoch = occurredAtEpoch,
                semanticType = SemanticType.INVEST_TRANSFER,
                category = Category.INVEST_TRANSFER,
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
                    accountId = investmentAccountId,
                    direction = EntryDirection.DEBIT,
                    amountCents = amountCents,
                ),
            ),
        )
    }
}
