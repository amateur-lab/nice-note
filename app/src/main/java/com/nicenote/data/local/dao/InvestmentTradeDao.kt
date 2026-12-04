package com.nicenote.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.nicenote.data.local.entity.InvestmentTradeEntity

@Dao
interface InvestmentTradeDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(trade: InvestmentTradeEntity)

    @Update
    suspend fun update(trade: InvestmentTradeEntity)

    @Query("SELECT * FROM investment_trades WHERE group_id = :groupId")
    suspend fun getByGroupId(groupId: String): InvestmentTradeEntity?

    /**
     * 按持仓聚合键取出全部交易，按发生时间与交易组 id 升序，供移动加权平均重放。
     */
    @Query(
        """
        SELECT * FROM investment_trades
        WHERE account_id = :accountId AND symbol = :symbol
        ORDER BY occurred_at_epoch ASC, group_id ASC
        """,
    )
    suspend fun getByPosition(accountId: String, symbol: String): List<InvestmentTradeEntity>

    @Query("DELETE FROM investment_trades WHERE group_id = :groupId")
    suspend fun deleteByGroupId(groupId: String): Int

    @Query("SELECT COUNT(*) FROM investment_trades")
    suspend fun count(): Int
}
