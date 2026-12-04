package com.nicenote.domain.model

/**
 * 投资买卖方向。
 */
enum class TradeSide {
    BUY,
    SELL,
}

/**
 * 投资持仓（technical-design.md §2.5）。
 * quantityMilli 为千分之一股，避免浮点；costCents 为当前持仓的总成本。
 * 该模型由 investment_trades 明细重算得出，是缓存视图而非唯一事实来源。
 */
data class InvestmentPosition(
    val id: String,
    val accountId: String,
    val symbol: String,
    val quantityMilli: Long,
    val costCents: Long,
    val marketValueCents: Long,
    val realizedPnlCents: Long,
    val updatedAt: Long,
)

/**
 * 单笔投资交易明细。持仓、成本与已实现盈亏均可由明细重放得到，
 * 修改/删除交易组时据此重算 investment_positions。
 */
data class InvestmentTrade(
    val groupId: String,
    val accountId: String,
    val symbol: String,
    val side: TradeSide,
    val quantityMilli: Long,
    val unitPriceCents: Long,
    val amountCents: Long,
    val costBasisCents: Long,
    val realizedPnlCents: Long,
    val occurredAtEpoch: Long,
)

/**
 * 写入投资交易时传给 TransactionManager 的草稿。
 * amountCents 必须等于 quantityMilli × unitPriceCents / 1000（向下取整到分）。
 */
data class InvestmentTradeDraft(
    val accountId: String,
    val symbol: String,
    val side: TradeSide,
    val quantityMilli: Long,
    val unitPriceCents: Long,
    val amountCents: Long,
)
