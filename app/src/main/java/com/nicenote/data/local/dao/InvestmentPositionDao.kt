package com.nicenote.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.nicenote.data.local.entity.InvestmentPositionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface InvestmentPositionDao {

    @Query("SELECT * FROM investment_positions ORDER BY account_id ASC, symbol ASC")
    fun observeAll(): Flow<List<InvestmentPositionEntity>>

    /**
     * 账户透视总资产用的持仓市值合计。市值未接行情前由重算逻辑按成本维护。
     */
    @Query("SELECT COALESCE(SUM(market_value_cents), 0) FROM investment_positions")
    fun observeTotalMarketValue(): Flow<Long>

    @Query(
        """
        SELECT * FROM investment_positions
        WHERE account_id = :accountId AND symbol = :symbol
        """,
    )
    suspend fun getByAccountAndSymbol(
        accountId: String,
        symbol: String,
    ): InvestmentPositionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(position: InvestmentPositionEntity)

    @Update
    suspend fun update(position: InvestmentPositionEntity)

    @Query(
        """
        DELETE FROM investment_positions
        WHERE account_id = :accountId AND symbol = :symbol
        """,
    )
    suspend fun deleteByAccountAndSymbol(accountId: String, symbol: String)

    @Query("SELECT COUNT(*) FROM investment_positions")
    suspend fun count(): Int
}
