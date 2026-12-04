package com.nicenote.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nicenote.domain.model.InvestmentTrade
import com.nicenote.domain.model.InvestmentTradeDraft
import com.nicenote.domain.model.TradeSide
import com.nicenote.domain.model.TransferGroup

/**
 * investment_trades 表：每笔投资交易一行，group_id 即主键。
 * 它是持仓回滚与盈亏重算的事实来源；investment_positions 为聚合缓存。
 */
@Entity(
    tableName = "investment_trades",
    foreignKeys = [
        ForeignKey(
            entity = TransferGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["group_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
        ),
    ],
    indices = [
        Index(
            value = ["account_id", "symbol", "occurred_at_epoch"],
            name = "idx_trade_position",
        ),
    ],
)
data class InvestmentTradeEntity(
    @PrimaryKey @ColumnInfo(name = "group_id") val groupId: String,
    @ColumnInfo(name = "account_id") val accountId: String,
    val symbol: String,
    val side: TradeSide,
    @ColumnInfo(name = "quantity_milli") val quantityMilli: Long,
    @ColumnInfo(name = "unit_price_cents") val unitPriceCents: Long,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    @ColumnInfo(name = "cost_basis_cents") val costBasisCents: Long,
    @ColumnInfo(name = "realized_pnl_cents") val realizedPnlCents: Long,
    @ColumnInfo(name = "occurred_at_epoch") val occurredAtEpoch: Long,
)

fun InvestmentTradeEntity.toDomain(): InvestmentTrade = InvestmentTrade(
    groupId = groupId,
    accountId = accountId,
    symbol = symbol,
    side = side,
    quantityMilli = quantityMilli,
    unitPriceCents = unitPriceCents,
    amountCents = amountCents,
    costBasisCents = costBasisCents,
    realizedPnlCents = realizedPnlCents,
    occurredAtEpoch = occurredAtEpoch,
)

fun InvestmentTradeDraft.toEntity(group: TransferGroup): InvestmentTradeEntity =
    InvestmentTradeEntity(
        groupId = group.id,
        accountId = accountId,
        symbol = symbol,
        side = side,
        quantityMilli = quantityMilli,
        unitPriceCents = unitPriceCents,
        amountCents = amountCents,
        // 成本与已实现盈亏由交易明细重放后回填
        costBasisCents = 0L,
        realizedPnlCents = 0L,
        occurredAtEpoch = group.occurredAtEpoch,
    )
