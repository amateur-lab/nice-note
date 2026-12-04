package com.nicenote.domain.usecase

import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TransferGroup
import com.nicenote.domain.repository.TransactionRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

/**
 * 基础记账（收入/支出）：生成交易组与单条分录，经 TransactionRepository 在事务内写入。
 * 交易组 id 遵循 BR-11：yyyy-MM-dd-HH-mm-ss-ff + 2 位序号。
 */
class RecordTransactionUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    private val sequence = AtomicInteger(0)

    suspend operator fun invoke(
        semanticType: SemanticType,
        accountId: String,
        amountCents: Long,
        subCategoryId: String?,
        note: String,
    ) {
        require(semanticType == SemanticType.EXPENSE || semanticType == SemanticType.INCOME) {
            "当前仅支持收入与支出记账"
        }
        require(amountCents > 0) { "金额必须大于 0" }

        val occurredAtEpoch = System.currentTimeMillis()
        val timestampText = formatTimestamp(occurredAtEpoch)
        val sequenceText = "%02d".format(
            Locale.US,
            Math.floorMod(sequence.getAndIncrement(), 100),
        )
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
                id = timestampText + sequenceText,
                timestampText = timestampText,
                occurredAtEpoch = occurredAtEpoch,
                semanticType = semanticType,
                category = category,
                subCategoryId = subCategoryId,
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

    private fun formatTimestamp(epochMillis: Long): String {
        val secondsPart = SimpleDateFormat("yyyy-MM-dd-HH-mm-ss", Locale.US)
            .format(Date(epochMillis))
        val hundredths = ((epochMillis % 1_000) / 10).toInt()
        return "$secondsPart-${"%02d".format(Locale.US, hundredths)}"
    }
}
