package lab.amateur.note.data.local.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import lab.amateur.note.data.local.entity.TransferGroupEntity
import lab.amateur.note.data.local.model.InvestmentSummaryRow
import lab.amateur.note.data.local.model.RecentExpenseRow
import lab.amateur.note.data.local.model.RecentRecordRow
import lab.amateur.note.data.local.model.SemanticTotalRow
import lab.amateur.note.data.local.model.SubCategoryTotalRow
import kotlinx.coroutines.flow.Flow

@Dao
interface TransferGroupDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(group: TransferGroupEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(groups: List<TransferGroupEntity>)

    @Query("SELECT * FROM transfer_groups WHERE id = :id")
    suspend fun getById(id: String): TransferGroupEntity?

    @Query("SELECT COUNT(*) FROM transfer_groups")
    suspend fun count(): Int

    /** 物理删除分类前的引用校验：是否有交易组引用该分类。 */
    @Query("SELECT COUNT(*) FROM transfer_groups WHERE sub_category_id = :subCategoryId")
    suspend fun countBySubCategoryId(subCategoryId: String): Int

    /** 物理删除细项前的引用校验：是否有交易组引用该细项。 */
    @Query("SELECT COUNT(*) FROM transfer_groups WHERE project_id = :projectId")
    suspend fun countByProjectId(projectId: String): Int

    @Query("DELETE FROM transfer_groups WHERE id = :id")
    suspend fun deleteById(id: String): Int

    /**
     * 最近记录（Paging 3）：按交易组聚合，金额取组内分录金额，账户名称去重拼接。
     * 查询不写 LIMIT：分页由 Room 的 LimitOffsetPagingSource 按 Pager 的
     * PagingConfig 追加 LIMIT/OFFSET。g.id 为交易组主键，GROUP BY g.id 后每行唯一；
     * ORDER BY 追加 g.id DESC 保证同一时间戳下顺序稳定，翻页不重不漏。
     * 联表查询标注 @Transaction；Room 首次加载会在事务内完成计数与取数。
     */
    @Transaction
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
        """,
    )
    fun recentRecordsPagingSource(): PagingSource<Int, RecentRecordRow>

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
     * 收支汇总：按语义类型聚合 startEpoch（含）至 endEpoch（不含）内的收入、支出、退款金额。
     * 区间由界面选择（本月/本年/至今/自定义），退款在 Repository 层按负支出处理（BR-07）。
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
    fun observeSemanticTotals(
        startEpoch: Long,
        endEpoch: Long,
    ): Flow<List<SemanticTotalRow>>

    /**
     * 支出分类占比：按 sub_category_id 聚合 startEpoch（含）至 endEpoch（不含）内的支出金额，降序。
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
    ): Flow<List<SubCategoryTotalRow>>

    /**
     * 收入分类占比：按 sub_category_id 聚合 startEpoch（含）至 endEpoch（不含）内的收入金额，降序。
     * sub_category_id 为 NULL 的收入单独成组。
     */
    @Query(
        """
        SELECT g.sub_category_id AS sub_category_id,
               SUM(e.amount_cents) AS total_cents
        FROM transfer_groups g
        INNER JOIN ledger_entries e ON e.group_id = g.id
        WHERE g.semantic_type = 'INCOME'
          AND g.occurred_at_epoch >= :startEpoch
          AND g.occurred_at_epoch < :endEpoch
        GROUP BY g.sub_category_id
        ORDER BY total_cents DESC
        """,
    )
    fun observeIncomeBySubCategory(
        startEpoch: Long,
        endEpoch: Long,
    ): Flow<List<SubCategoryTotalRow>>

    /**
     * 投资透视聚合：所有投资账户当前余额合计（快照）+
     * 统计区间内投资账户转入/转出，以及 INVEST_TRADE 买入/卖出合计。
     *
     * 转入/转出取涉及 INVESTMENT 账户的 TRANSFER（含历史 INVEST_TRANSFER）：
     * 投资账户 DEBIT 为转入，CREDIT 为转出。买入/卖出取 INVEST_TRADE：
     * CREDIT 为买入，DEBIT 为卖出。
     */
    @Query(
        """
        SELECT
            (SELECT COALESCE(SUM(balance_cents), 0)
             FROM accounts
             WHERE type = 'INVESTMENT') AS total_balance_cents,
            COALESCE(SUM(CASE WHEN e.direction = 'CREDIT' THEN e.amount_cents ELSE 0 END), 0)
                AS buy_cents,
            COALESCE(SUM(CASE WHEN e.direction = 'DEBIT' THEN e.amount_cents ELSE 0 END), 0)
                AS sell_cents,
            (SELECT COALESCE(SUM(ei.amount_cents), 0)
             FROM ledger_entries ei
             INNER JOIN transfer_groups gi ON gi.id = ei.group_id
             INNER JOIN accounts ai ON ai.id = ei.account_id
             WHERE gi.semantic_type IN ('TRANSFER', 'INVEST_TRANSFER')
               AND ai.type = 'INVESTMENT'
               AND ei.direction = 'DEBIT'
               AND gi.occurred_at_epoch >= :startEpoch
               AND gi.occurred_at_epoch < :endEpoch) AS transfer_in_cents,
            (SELECT COALESCE(SUM(eo.amount_cents), 0)
             FROM ledger_entries eo
             INNER JOIN transfer_groups go ON go.id = eo.group_id
             INNER JOIN accounts ao ON ao.id = eo.account_id
             WHERE go.semantic_type IN ('TRANSFER', 'INVEST_TRANSFER')
               AND ao.type = 'INVESTMENT'
               AND eo.direction = 'CREDIT'
               AND go.occurred_at_epoch >= :startEpoch
               AND go.occurred_at_epoch < :endEpoch) AS transfer_out_cents
        FROM ledger_entries e
        INNER JOIN transfer_groups g ON g.id = e.group_id
        WHERE g.semantic_type = 'INVEST_TRADE'
          AND g.occurred_at_epoch >= :startEpoch
          AND g.occurred_at_epoch < :endEpoch
        """,
    )
    fun observeInvestmentSummary(
        startEpoch: Long,
        endEpoch: Long,
    ): Flow<InvestmentSummaryRow>
}
