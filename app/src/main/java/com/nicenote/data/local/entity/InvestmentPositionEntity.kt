package com.nicenote.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nicenote.domain.model.InvestmentPosition

/**
 * investment_positions 表（technical-design.md §2.5）。
 * 按 (account_id, symbol) 聚合持仓；由 investment_trades 明细重算，是缓存表。
 */
@Entity(
    tableName = "investment_positions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
        ),
    ],
    indices = [
        Index(
            value = ["account_id", "symbol"],
            unique = true,
            name = "idx_position_account_symbol",
        ),
    ],
)
data class InvestmentPositionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "account_id") val accountId: String,
    val symbol: String,
    @ColumnInfo(name = "quantity_milli") val quantityMilli: Long,
    @ColumnInfo(name = "cost_cents") val costCents: Long,
    @ColumnInfo(name = "market_value_cents") val marketValueCents: Long,
    @ColumnInfo(name = "realized_pnl_cents") val realizedPnlCents: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

fun InvestmentPositionEntity.toDomain(): InvestmentPosition = InvestmentPosition(
    id = id,
    accountId = accountId,
    symbol = symbol,
    quantityMilli = quantityMilli,
    costCents = costCents,
    marketValueCents = marketValueCents,
    realizedPnlCents = realizedPnlCents,
    updatedAt = updatedAt,
)
