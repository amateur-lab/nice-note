package com.nicenote.domain.usecase

import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.InvestmentTradeDraft
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TradeSide
import com.nicenote.domain.model.TransferGroup
import com.nicenote.domain.repository.TransactionRepository
import com.nicenote.domain.util.TimeUtils
import com.nicenote.domain.util.calculateTradeAmountCents
import javax.inject.Inject

/**
 * 修改交易组：保留原 id，允许更新发生时间；由 TransactionManager 在同一事务内
 * 反向回滚旧分录影响后再应用新分录。投资交易同时按新明细重算持仓。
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
        tradeSymbol: String? = null,
        tradeSide: TradeSide? = null,
        quantityMilli: Long? = null,
        unitPriceCents: Long? = null,
    ) {
        // 投资交易的金额由数量 × 单价计算，不使用调用方传入的 amountCents。
        if (semanticType != SemanticType.INVEST_TRADE) {
            require(amountCents > 0) { "金额必须大于 0" }
        }

        val category = when (semanticType) {
            SemanticType.EXPENSE -> Category.EXPENSE
            SemanticType.INCOME -> Category.INCOME
            SemanticType.CREDIT_CARD_REPAY -> Category.CREDIT_CARD_REPAY
            SemanticType.TRANSFER -> Category.TRANSFER
            SemanticType.INVEST_TRANSFER -> Category.INVEST_TRANSFER
            SemanticType.INVEST_TRADE -> Category.INVEST_TRADE
            else -> throw IllegalArgumentException("暂不支持修改该类型记录")
        }

        var positionTrade: InvestmentTradeDraft? = null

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
                val symbol = requireNotNull(tradeSymbol) { "请填写标的名称/代码" }.trim()
                require(symbol.isNotEmpty()) { "请填写标的名称/代码" }
                val side = requireNotNull(tradeSide) { "请选择买卖方向" }
                val quantity = requireNotNull(quantityMilli) { "请填写数量" }
                val unitPrice = requireNotNull(unitPriceCents) { "请填写单价" }
                require(quantity > 0) { "数量必须大于 0" }
                require(unitPrice > 0) { "单价必须大于 0" }
                val tradeAmountCents = calculateTradeAmountCents(quantity, unitPrice)
                require(tradeAmountCents > 0) { "成交金额必须大于 0" }
                positionTrade = InvestmentTradeDraft(
                    accountId = accountId,
                    symbol = symbol,
                    side = side,
                    quantityMilli = quantity,
                    unitPriceCents = unitPrice,
                    amountCents = tradeAmountCents,
                )
                listOf(
                    LedgerEntryDraft(
                        accountId = accountId,
                        direction = if (side == TradeSide.BUY) {
                            EntryDirection.CREDIT
                        } else {
                            EntryDirection.DEBIT
                        },
                        amountCents = tradeAmountCents,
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
            positionTrade = positionTrade,
        )
    }
}
