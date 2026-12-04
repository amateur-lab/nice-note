package com.nicenote.domain.usecase

import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.InvestmentTradeDraft
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TradeSide
import com.nicenote.domain.model.TransferGroup
import com.nicenote.domain.repository.TransactionRepository
import com.nicenote.domain.util.TransferGroupIdGenerator
import com.nicenote.domain.util.calculateTradeAmountCents
import javax.inject.Inject

/**
 * 投资交易（INVEST_TRADE）：
 * - 成交金额由数量 × 单价计算并向下取整到分，用户不可单独编辑；
 * - 只对投资账户现金生成一条分录（买入 CREDIT 减少现金，卖出 DEBIT 增加现金）；
 * - 标的、数量、单价、成本与已实现盈亏写入 investment_trades，持仓由明细重算。
 */
class RecordInvestmentTradeUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        accountId: String,
        symbol: String,
        side: TradeSide,
        quantityMilli: Long,
        unitPriceCents: Long,
        note: String,
        occurredAtEpoch: Long,
    ) {
        val trimmedSymbol = symbol.trim()
        require(trimmedSymbol.isNotEmpty()) { "请填写标的名称/代码" }
        require(quantityMilli > 0) { "数量必须大于 0" }
        require(unitPriceCents > 0) { "单价必须大于 0" }

        val amountCents = calculateTradeAmountCents(quantityMilli, unitPriceCents)
        require(amountCents > 0) { "成交金额必须大于 0" }

        val generated = TransferGroupIdGenerator.generate(occurredAtEpoch)
        val direction = if (side == TradeSide.BUY) {
            EntryDirection.CREDIT
        } else {
            EntryDirection.DEBIT
        }

        transactionRepository.recordGroup(
            group = TransferGroup(
                id = generated.id,
                timestampText = generated.timestampText,
                occurredAtEpoch = occurredAtEpoch,
                semanticType = SemanticType.INVEST_TRADE,
                category = Category.INVEST_TRADE,
                subCategoryId = null,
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
            positionTrade = InvestmentTradeDraft(
                accountId = accountId,
                symbol = trimmedSymbol,
                side = side,
                quantityMilli = quantityMilli,
                unitPriceCents = unitPriceCents,
                amountCents = amountCents,
            ),
        )
    }
}
