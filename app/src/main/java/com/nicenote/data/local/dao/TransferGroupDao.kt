package com.nicenote.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nicenote.data.local.entity.TransferGroupEntity
import com.nicenote.data.local.model.InvestmentFlowRow
import com.nicenote.data.local.model.RecentExpenseRow
import com.nicenote.data.local.model.RecentRecordRow
import com.nicenote.data.local.model.SemanticTotalRow
import com.nicenote.data.local.model.SubCategoryExpenseRow
import kotlinx.coroutines.flow.Flow

@Dao
interface TransferGroupDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(group: TransferGroupEntity)

    @Query("SELECT * FROM transfer_groups WHERE id = :id")
    suspend fun getById(id: String): TransferGroupEntity?

    @Query("SELECT COUNT(*) FROM transfer_groups")
    suspend fun count(): Int

    @Query("DELETE FROM transfer_groups WHERE id = :id")
    suspend fun deleteById(id: String): Int

    /**
     * 最近记录：按交易组聚合，金额取组内分录金额，账户名称去重拼接。
     */
    @Query(
        """
        SELECT g.id AS id,
               g.semantic_type AS semantic_type,
               g.category AS category,
               g.sub_category_id AS sub_category_id,
               g.note AS note,
               g.occurred_at_epoch AS occurred_at_epoch,
               MAX(e.amount_cents) AS amount_cents,
               GROUP_CONCAT(DISTINCT a.name) AS account_names,
               MAX(e.direction) AS entry_direction
        FROM transfer_groups g
        INNER JOIN ledger_entries e ON e.group_id = g.id
        INNER JOIN accounts a ON a.id = e.account_id
        GROUP BY g.id
        ORDER BY g.occurred_at_epoch DESC, g.id DESC
        LIMIT :limit
        """,
    )
    fun observeRecent(limit: Int): Flow<List<RecentRecordRow>>

    /**
     * 退款/报销表单的“关联原支出”下拉：最近 [limit] 条支出交易组（EXPENSE），
     * 按发生时间倒序。
     */
    @Query(
        """
        SELECT g.id AS group_id,
               g.occurred_at_epoch AS occurred_at_epoch,
               MAX(e.amount_cents) AS amount_cents,
               g.note AS note,
               GROUP_CONCAT(DISTINCT a.name) AS account_names
        FROM transfer_groups g
        INNER JOIN ledger_entries e ON e.group_id = g.id
        INNER JOIN accounts a ON a.id = e.account_id
        WHERE g.semantic_type = 'EXPENSE'
        GROUP BY g.id
        ORDER BY g.occurred_at_epoch DESC, g.id DESC
        LIMIT :limit
        """,
    )
    fun observeRecentExpenses(limit: Int): Flow<List<RecentExpenseRow>>

    /**
     * 月度收支汇总：按语义类型聚合 startEpoch（含）至 endEpoch（不含）内的收入、支出、退款金额。
     * 退款在 Repository 层按负支出处理（BR-07）。
     */
    @Query(
        """
        SELECT g.semantic_type AS semantic_type,
               SUM(e.amount_cents) AS total_cents
        FROM transfer_groups g
        INNER JOIN ledger_entries e ON e.group_id = g.id
        WHERE g.semantic_type IN ('INCOME', 'EXPENSE', 'REFUND')
          AND g.occurred_at_epoch >= :startEpoch
          AND g.occurred_at_epoch < :endEpoch
        GROUP BY g.semantic_type
        """,
    )
    fun observeMonthlyTotals(
        startEpoch: Long,
        endEpoch: Long,
    ): Flow<List<SemanticTotalRow>>

    /**
     * 月度支出类别占比：按 sub_category_id 聚合 startEpoch（含）至 endEpoch（不含）内的支出金额，降序。
     * sub_category_id 为 NULL 的支出单独成组。
     */
    @Query(
        """
        SELECT g.sub_category_id AS sub_category_id,
               SUM(e.amount_cents) AS total_cents
        FROM transfer_groups g
        INNER JOIN ledger_entries e ON e.group_id = g.id
        WHERE g.semantic_type = 'EXPENSE'
          AND g.occurred_at_epoch >= :startEpoch
          AND g.occurred_at_epoch < :endEpoch
        GROUP BY g.sub_category_id
        ORDER BY total_cents DESC
        """,
    )
    fun observeExpenseBySubCategory(
        startEpoch: Long,
        endEpoch: Long,
    ): Flow<List<SubCategoryExpenseRow>>

    /**
     * 月度投资现金流：按账户聚合投资交易分录。
     * CREDIT 为买入（现金减少），DEBIT 为卖出（现金增加）。
     */
    @Query(
        """
        SELECT e.account_id AS account_id,
               e.direction AS direction,
               SUM(e.amount_cents) AS total_cents
        FROM ledger_entries e
        INNER JOIN transfer_groups g ON g.id = e.group_id
        WHERE g.semantic_type = 'INVEST_TRADE'
          AND g.occurred_at_epoch >= :startEpoch
          AND g.occurred_at_epoch < :endEpoch
        GROUP BY e.account_id, e.direction
        """,
    )
    fun observeInvestmentFlows(
        startEpoch: Long,
        endEpoch: Long,
    ): Flow<List<InvestmentFlowRow>>
}
