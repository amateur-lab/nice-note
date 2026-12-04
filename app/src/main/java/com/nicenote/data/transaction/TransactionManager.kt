package com.nicenote.data.transaction

import androidx.room.withTransaction
import com.nicenote.data.local.NiceNoteDatabase
import com.nicenote.data.local.dao.AccountDao
import com.nicenote.data.local.dao.InvestmentPositionDao
import com.nicenote.data.local.dao.InvestmentTradeDao
import com.nicenote.data.local.dao.LedgerEntryDao
import com.nicenote.data.local.dao.TransferGroupDao
import com.nicenote.data.local.entity.InvestmentPositionEntity
import com.nicenote.data.local.entity.InvestmentTradeEntity
import com.nicenote.data.local.entity.LedgerEntryEntity
import com.nicenote.data.local.entity.toEntity
import com.nicenote.domain.exception.CreditLimitExceededException
import com.nicenote.domain.exception.InsufficientBalanceException
import com.nicenote.domain.exception.InsufficientHoldingException
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.InvestmentTradeDraft
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TradeSide
import com.nicenote.domain.model.TransferGroup
import com.nicenote.domain.util.calculateSoldCostCents
import com.nicenote.domain.util.calculateTradeAmountCents
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 写操作统一入口（technical-design.md §4.1 / §4.2 / §4.3）。
 *
 * 所有写入在同一 Room 事务内完成；修改与删除都必须先反向应用旧分录，
 * 再写入新数据或删除交易组，任一步失败整笔回滚。
 *
 * 投资交易额外写入 investment_trades 明细，并在同一事务内按明细重算
 * investment_positions（移动加权平均），因此修改/删除也能精确回滚。
 */
@Singleton
class TransactionManager @Inject constructor(
    private val database: NiceNoteDatabase,
    private val accountDao: AccountDao,
    private val transferGroupDao: TransferGroupDao,
    private val ledgerEntryDao: LedgerEntryDao,
    private val investmentPositionDao: InvestmentPositionDao,
    private val investmentTradeDao: InvestmentTradeDao,
) {

    suspend fun recordGroup(
        group: TransferGroup,
        entries: List<LedgerEntryDraft>,
        positionTrade: InvestmentTradeDraft? = null,
    ) {
        database.withTransaction {
            validate(group, entries, positionTrade)

            // 必须先更新余额并回读新值，再构造分录，否则 balanceAfterCents 为旧值
            val appliedEntries = entries.map { applyEntry(it) }
            insertGroupAndEntries(group, appliedEntries)

            if (positionTrade != null) {
                investmentTradeDao.insert(positionTrade.toEntity(group))
                recomputePosition(positionTrade.accountId, positionTrade.symbol)
            }
        }
    }

    suspend fun updateGroup(
        oldGroupId: String,
        newGroup: TransferGroup,
        newEntries: List<LedgerEntryDraft>,
        positionTrade: InvestmentTradeDraft? = null,
    ) {
        require(newGroup.id == oldGroupId) { "修改交易组时 id 必须保持不变" }
        database.withTransaction {
            require(transferGroupDao.getById(oldGroupId) != null) {
                "交易组不存在：$oldGroupId"
            }
            validate(newGroup, newEntries, positionTrade)

            val oldEntries = ledgerEntryDao.getByGroupId(oldGroupId)
            val oldTrade = investmentTradeDao.getByGroupId(oldGroupId)

            // 1. 反向应用旧分录，恢复账户余额 / 信用卡欠款
            reverseAppliedEntries(oldEntries)
            // 2. 删除旧交易组及其分录、投资交易明细
            ledgerEntryDao.deleteByGroupId(oldGroupId)
            investmentTradeDao.deleteByGroupId(oldGroupId)
            transferGroupDao.deleteById(oldGroupId)
            // 3. 应用新分录并写入
            val appliedEntries = newEntries.map { applyEntry(it) }
            insertGroupAndEntries(newGroup, appliedEntries)
            if (positionTrade != null) {
                investmentTradeDao.insert(positionTrade.toEntity(newGroup))
            }
            // 4. 重算受影响的持仓（旧标的可能因此清空，新标的重新累计）
            affectedPositions(oldTrade, positionTrade).forEach { (accountId, symbol) ->
                try {
                    recomputePosition(accountId, symbol)
                } catch (_: InsufficientHoldingException) {
                    throw InsufficientHoldingException(
                        "修改后将导致 $symbol 的后续卖出超过持仓，请调整数量或先删除相关记录",
                    )
                }
            }
        }
    }

    suspend fun deleteGroup(groupId: String) {
        database.withTransaction {
            require(transferGroupDao.getById(groupId) != null) {
                "交易组不存在：$groupId"
            }
            val entries = ledgerEntryDao.getByGroupId(groupId)
            val trade = investmentTradeDao.getByGroupId(groupId)

            // 反向应用分录恢复余额后，再删除交易组、分录与投资交易明细
            reverseAppliedEntries(entries)
            ledgerEntryDao.deleteByGroupId(groupId)
            investmentTradeDao.deleteByGroupId(groupId)
            transferGroupDao.deleteById(groupId)

            if (trade != null) {
                // 若该交易已被后续买卖引用，重放会失败并让整个删除回滚
                try {
                    recomputePosition(trade.accountId, trade.symbol)
                } catch (_: InsufficientHoldingException) {
                    throw InsufficientHoldingException(
                        "删除后将导致 ${trade.symbol} 的后续卖出超过持仓，请先删除相关卖出记录",
                    )
                }
            }
        }
    }

    private suspend fun validate(
        group: TransferGroup,
        entries: List<LedgerEntryDraft>,
        positionTrade: InvestmentTradeDraft?,
    ) {
        require(group.id.isNotBlank()) { "交易组 id 不能为空" }
        require(entries.isNotEmpty()) { "交易组至少需要一条分录" }
        entries.forEach { entry ->
            require(entry.amountCents > 0) { "分录金额必须大于 0" }
        }

        when (group.semanticType) {
            SemanticType.TRANSFER -> {
                require(positionTrade == null) { "转账不能携带投资交易明细" }
                val (from, to) = requireTwoEntryTransfer(entries)
                require(from.accountId != to.accountId) { "转出账户与转入账户不能相同" }
                val fromAccount = requireAccount(from.accountId)
                val toAccount = requireAccount(to.accountId)
                // 信用卡按 FR-04 不支持转账（转入/转出均不允许）
                require(fromAccount.type != AccountType.CREDIT) { "信用卡不支持转账" }
                require(toAccount.type != AccountType.CREDIT) { "信用卡不支持转账" }
            }

            SemanticType.INVEST_TRANSFER -> {
                require(positionTrade == null) { "投资划转不能携带投资交易明细" }
                val (from, to) = requireTwoEntryTransfer(entries)
                require(from.accountId != to.accountId) { "转出账户与投资账户不能相同" }
                val fromAccount = requireAccount(from.accountId)
                val toAccount = requireAccount(to.accountId)
                require(
                    fromAccount.type == AccountType.BANK_DEBIT ||
                        fromAccount.type == AccountType.CASH,
                ) { "投资划转只能从借记卡或现金账户转出" }
                require(toAccount.type == AccountType.INVESTMENT) { "转入账户必须是投资账户" }
            }

            SemanticType.INVEST_TRADE -> validateInvestTrade(entries, positionTrade)

            else -> require(positionTrade == null) { "非投资交易不能携带投资交易明细" }
        }
    }

    private fun requireTwoEntryTransfer(
        entries: List<LedgerEntryDraft>,
    ): Pair<LedgerEntryDraft, LedgerEntryDraft> {
        require(entries.size == 2) { "转账必须生成两条分录" }
        val credit = entries.firstOrNull { it.direction == EntryDirection.CREDIT }
            ?: throw IllegalArgumentException("转账缺少转出分录")
        val debit = entries.firstOrNull { it.direction == EntryDirection.DEBIT }
            ?: throw IllegalArgumentException("转账缺少转入分录")
        require(credit.amountCents == debit.amountCents) { "转出与转入金额必须一致" }
        return credit to debit
    }

    private suspend fun validateInvestTrade(
        entries: List<LedgerEntryDraft>,
        trade: InvestmentTradeDraft?,
    ) {
        val positionTrade = trade
            ?: throw IllegalArgumentException("投资交易缺少交易明细")
        require(positionTrade.symbol.isNotBlank()) { "标的名称/代码不能为空" }
        require(positionTrade.quantityMilli > 0) { "数量必须大于 0" }
        require(positionTrade.unitPriceCents > 0) { "单价必须大于 0" }
        require(positionTrade.amountCents > 0) { "成交金额必须大于 0" }
        require(entries.size == 1) { "投资交易只生成一条现金分录" }

        val entry = entries.single()
        require(entry.accountId == positionTrade.accountId) { "分录账户与投资账户不一致" }
        require(entry.amountCents == positionTrade.amountCents) { "分录金额与成交金额不一致" }
        require(
            entry.direction == if (positionTrade.side == TradeSide.BUY) {
                EntryDirection.CREDIT
            } else {
                EntryDirection.DEBIT
            },
        ) { "买卖方向与分录方向不一致" }
        require(
            positionTrade.amountCents == calculateTradeAmountCents(
                positionTrade.quantityMilli,
                positionTrade.unitPriceCents,
            ),
        ) { "成交金额必须等于数量 × 单价（向下取整到分）" }

        val account = requireAccount(positionTrade.accountId)
        require(account.type == AccountType.INVESTMENT) { "投资交易账户必须是投资账户" }
    }

    private suspend fun requireAccount(accountId: String) =
        accountDao.getById(accountId)
            ?: throw IllegalArgumentException("账户不存在：$accountId")

    private suspend fun reverseAppliedEntries(entries: List<LedgerEntryEntity>) {
        entries.forEach { entry ->
            applyEntry(
                LedgerEntryDraft(
                    accountId = entry.accountId,
                    direction = entry.direction.reversed(),
                    amountCents = entry.amountCents,
                ),
            )
        }
    }

    private suspend fun insertGroupAndEntries(
        group: TransferGroup,
        appliedEntries: List<AppliedEntry>,
    ) {
        transferGroupDao.insert(group.toEntity())
        ledgerEntryDao.insertAll(
            appliedEntries.map { applied ->
                LedgerEntryEntity(
                    id = UUID.randomUUID().toString(),
                    groupId = group.id,
                    accountId = applied.accountId,
                    direction = applied.direction,
                    amountCents = applied.amountCents,
                    balanceAfterCents = applied.balanceAfterCents,
                    occurredAtEpoch = group.occurredAtEpoch,
                )
            },
        )
    }

    /**
     * 按 investment_trades 重放某个 (账户, 标的) 的完整交易历史：
     * - 买入：数量与成本累加；
     * - 卖出：按移动加权平均计算卖出成本与已实现盈亏，并回填到该笔明细；
     * - 持仓市值在接入行情/手动估值前按剩余成本维护。
     * 明细全部删除时同步删除持仓缓存行。
     */
    private suspend fun recomputePosition(accountId: String, symbol: String) {
        val trades = investmentTradeDao.getByPosition(accountId, symbol)
        if (trades.isEmpty()) {
            investmentPositionDao.deleteByAccountAndSymbol(accountId, symbol)
            return
        }

        var quantityMilli = 0L
        var costCents = 0L
        var realizedPnlCents = 0L

        trades.forEach { trade ->
            when (trade.side) {
                TradeSide.BUY -> {
                    if (trade.costBasisCents != 0L || trade.realizedPnlCents != 0L) {
                        investmentTradeDao.update(
                            trade.copy(costBasisCents = 0L, realizedPnlCents = 0L),
                        )
                    }
                    quantityMilli = Math.addExact(quantityMilli, trade.quantityMilli)
                    costCents = Math.addExact(costCents, trade.amountCents)
                }

                TradeSide.SELL -> {
                    if (trade.quantityMilli > quantityMilli) {
                        throw InsufficientHoldingException(
                            "持仓数量不足，无法卖出 ${trade.symbol}",
                        )
                    }
                    val soldCostCents = calculateSoldCostCents(
                        costCents = costCents,
                        soldQuantityMilli = trade.quantityMilli,
                        heldQuantityMilli = quantityMilli,
                    )
                    val tradePnlCents = trade.amountCents - soldCostCents
                    if (trade.costBasisCents != soldCostCents ||
                        trade.realizedPnlCents != tradePnlCents
                    ) {
                        investmentTradeDao.update(
                            trade.copy(
                                costBasisCents = soldCostCents,
                                realizedPnlCents = tradePnlCents,
                            ),
                        )
                    }
                    quantityMilli -= trade.quantityMilli
                    costCents -= soldCostCents
                    realizedPnlCents = Math.addExact(realizedPnlCents, tradePnlCents)
                }
            }
        }

        val existing = investmentPositionDao.getByAccountAndSymbol(accountId, symbol)
        val now = System.currentTimeMillis()
        if (existing == null) {
            investmentPositionDao.insert(
                InvestmentPositionEntity(
                    id = UUID.randomUUID().toString(),
                    accountId = accountId,
                    symbol = symbol,
                    quantityMilli = quantityMilli,
                    costCents = costCents,
                    marketValueCents = costCents,
                    realizedPnlCents = realizedPnlCents,
                    updatedAt = now,
                ),
            )
        } else {
            investmentPositionDao.update(
                existing.copy(
                    quantityMilli = quantityMilli,
                    costCents = costCents,
                    marketValueCents = costCents,
                    realizedPnlCents = realizedPnlCents,
                    updatedAt = now,
                ),
            )
        }
    }

    private fun affectedPositions(
        oldTrade: InvestmentTradeEntity?,
        newTrade: InvestmentTradeDraft?,
    ): Set<Pair<String, String>> = buildSet {
        oldTrade?.let { add(it.accountId to it.symbol) }
        newTrade?.let { add(it.accountId to it.symbol) }
    }

    private suspend fun applyEntry(draft: LedgerEntryDraft): AppliedEntry {
        val account = accountDao.getById(draft.accountId)
            ?: throw IllegalArgumentException("账户不存在：${draft.accountId}")

        val updatedRows = when {
            account.type == AccountType.CREDIT && draft.direction == EntryDirection.CREDIT ->
                accountDao.increaseCreditDebt(account.id, draft.amountCents)

            account.type == AccountType.CREDIT ->
                accountDao.decreaseCreditDebt(account.id, draft.amountCents)

            draft.direction == EntryDirection.CREDIT ->
                accountDao.decreaseAssetBalance(account.id, draft.amountCents)

            else ->
                accountDao.increaseAssetBalance(account.id, draft.amountCents)
        }

        if (updatedRows == 0) {
            when {
                account.type == AccountType.CREDIT && draft.direction == EntryDirection.CREDIT ->
                    throw CreditLimitExceededException()

                account.type == AccountType.CREDIT && draft.direction == EntryDirection.DEBIT ->
                    throw InsufficientBalanceException("信用卡当前欠款不足")

                else ->
                    throw InsufficientBalanceException()
            }
        }

        val balanceAfterCents = accountDao.getBalanceCents(account.id)
            ?: throw IllegalStateException("账户余额读取失败：${account.id}")

        return AppliedEntry(
            accountId = account.id,
            direction = draft.direction,
            amountCents = draft.amountCents,
            balanceAfterCents = balanceAfterCents,
        )
    }

    private data class AppliedEntry(
        val accountId: String,
        val direction: EntryDirection,
        val amountCents: Long,
        val balanceAfterCents: Long,
    )
}
