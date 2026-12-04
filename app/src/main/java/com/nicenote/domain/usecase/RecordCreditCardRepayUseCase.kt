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
 * 信用卡还款（CREDIT_CARD_REPAY）：付款账户减少、信用卡欠款减少，两条分录，不生成债务记录。
 * 两项余额校验由 TransactionManager 的原子 SQL 最终保证。
 */
class RecordCreditCardRepayUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        payerAccountId: String,
        creditCardAccountId: String,
        amountCents: Long,
        note: String,
    ) {
        require(amountCents > 0) { "还款金额必须大于 0" }
        require(payerAccountId != creditCardAccountId) { "付款账户与信用卡不能相同" }

        val occurredAtEpoch = System.currentTimeMillis()
        val generated = TransferGroupIdGenerator.generate(occurredAtEpoch)

        transactionRepository.recordGroup(
            group = TransferGroup(
                id = generated.id,
                timestampText = generated.timestampText,
                occurredAtEpoch = occurredAtEpoch,
                semanticType = SemanticType.CREDIT_CARD_REPAY,
                category = Category.CREDIT_CARD_REPAY,
                subCategoryId = null,
                projectId = null,
                note = note.trim(),
                linkedGroupId = null,
            ),
            entries = listOf(
                LedgerEntryDraft(
                    accountId = payerAccountId,
                    direction = EntryDirection.CREDIT,
                    amountCents = amountCents,
                ),
                LedgerEntryDraft(
                    accountId = creditCardAccountId,
                    direction = EntryDirection.DEBIT,
                    amountCents = amountCents,
                ),
            ),
        )
    }
}
