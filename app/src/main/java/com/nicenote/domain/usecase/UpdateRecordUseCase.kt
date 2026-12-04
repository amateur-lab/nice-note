package com.nicenote.domain.usecase

import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TradeSide
import com.nicenote.domain.model.TransferGroup
import com.nicenote.domain.repository.TransactionRepository
import com.nicenote.domain.util.TimeUtils
import javax.inject.Inject

/**
 * 修改交易组：保留原 id，允许更新发生时间；由 TransactionManager 在同一事务内
 * 反向回滚旧分录影响后再应用新分录。投资交易同样只重建单条现金分录。
 */
class UpdateRecordUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        groupId: String,
        occurredAtEpoch: Long,
        semanticType: SemanticType,
        accountId: String,
        targetAccountId: String?,
        amountCents: Long,
        subCategoryId: String?,
        projectId: String?,
        linkedGroupId: String?,
        note: String,
        tradeSide: TradeSide? = null,
    ) {
        require(amountCents > 0) { "金额必须大于 0" }

        val category = when (semanticType) {
            SemanticType.EXPENSE -> Category.EXPENSE
            SemanticType.INCOME -> Category.INCOME
            SemanticType.CREDIT_CARD_REPAY -> Category.CREDIT_CARD_REPAY
            SemanticType.TRANSFER -> Category.TRANSFER
            SemanticType.INVEST_TRANSFER -> Category.INVEST_TRANSFER
            SemanticType.INVEST_TRADE -> Category.INVEST_TRADE
            else -> throw IllegalArgumentException("暂不支持修改该类型记录")
        }

        val entries = when (semanticType) {
            SemanticType.CREDIT_CARD_REPAY -> {
                val cardId = requireNotNull(targetAccountId) { "请选择要还款的信用卡" }
                require(cardId != accountId) { "付款账户与信用卡不能相同" }
                listOf(
                    LedgerEntryDraft(
                        accountId = accountId,
                        direction = EntryDirection.CREDIT,
                        amountCents = amountCents,
                    ),
                    LedgerEntryDraft(
                        accountId = cardId,
                        direction = EntryDirection.DEBIT,
                        amountCents = amountCents,
                    ),
                )
            }

            SemanticType.TRANSFER, SemanticType.INVEST_TRANSFER -> {
                val toAccountId = requireNotNull(targetAccountId) { "请选择转入账户" }
                require(toAccountId != accountId) { "转出账户与转入账户不能相同" }
                listOf(
                    LedgerEntryDraft(
                        accountId = accountId,
                        direction = EntryDirection.CREDIT,
                        amountCents = amountCents,
                    ),
                    LedgerEntryDraft(
                        accountId = toAccountId,
                        direction = EntryDirection.DEBIT,
                        amountCents = amountCents,
                    ),
                )
            }

            SemanticType.INVEST_TRADE -> {
                val side = requireNotNull(tradeSide) { "请选择买卖方向" }
                listOf(
                    LedgerEntryDraft(
                        accountId = accountId,
                        direction = if (side == TradeSide.BUY) {
                            EntryDirection.CREDIT
                        } else {
                            EntryDirection.DEBIT
                        },
                        amountCents = amountCents,
                    ),
                )
            }

            else -> listOf(
                LedgerEntryDraft(
                    accountId = accountId,
                    direction = if (semanticType == SemanticType.EXPENSE) {
                        EntryDirection.CREDIT
                    } else {
                        EntryDirection.DEBIT
                    },
                    amountCents = amountCents,
                ),
            )
        }

        transactionRepository.updateGroup(
            oldGroupId = groupId,
            newGroup = TransferGroup(
                id = groupId,
                timestampText = TimeUtils.formatTimestampText(occurredAtEpoch),
                occurredAtEpoch = occurredAtEpoch,
                semanticType = semanticType,
                category = category,
                subCategoryId = subCategoryId,
                projectId = projectId,
                note = note.trim(),
                linkedGroupId = linkedGroupId,
            ),
            entries = entries,
        )
    }
}
