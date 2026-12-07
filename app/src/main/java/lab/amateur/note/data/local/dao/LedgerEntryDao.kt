package lab.amateur.note.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import lab.amateur.note.data.local.entity.LedgerEntryEntity
import lab.amateur.note.data.local.model.AccountEntryRow
import lab.amateur.note.data.local.model.AccountLastEntryRow
import lab.amateur.note.data.local.model.ExportRow
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerEntryDao {

    @Insert
    suspend fun insertAll(entries: List<LedgerEntryEntity>)

    @Query("SELECT * FROM ledger_entries WHERE group_id = :groupId ORDER BY id ASC")
    suspend fun getByGroupId(groupId: String): List<LedgerEntryEntity>

    /**
     * v2 备份导出：查询时间范围内（按交易组时间过滤）的全部分录及交易组信息。
     * startEpochMillis / endEpochMillis 为 null 表示该端不设限；排序遵循 technical-design.md §7：
     * occurred_at_epoch ASC, group_id, entry_id。
     *
     * 账户、分类、项目、往来对象与债务由各自快照查询提供，分录行只保存引用 id，
     * 导入时按 id 精确恢复，不再依赖名称去重或债务重放。
     */
    @Query(
        """
        SELECT e.group_id AS group_id,
               g.timestamp_text AS timestamp_text,
               g.occurred_at_epoch AS occurred_at_epoch,
               g.semantic_type AS semantic_type,
               g.category AS category,
               g.sub_category_id AS sub_category_id,
               g.project_id AS project_id,
               g.note AS note,
               g.linked_group_id AS linked_group_id,
               e.account_id AS account_id,
               e.direction AS direction,
               e.amount_cents AS amount_cents,
               e.balance_after_cents AS balance_after_cents
        FROM ledger_entries e
        INNER JOIN transfer_groups g ON g.id = e.group_id
        WHERE (:startEpochMillis IS NULL OR g.occurred_at_epoch >= :startEpochMillis)
          AND (:endEpochMillis IS NULL OR g.occurred_at_epoch < :endEpochMillis)
        ORDER BY g.occurred_at_epoch ASC, g.id ASC, e.id ASC
        """,
    )
    suspend fun getExportRows(
        startEpochMillis: Long?,
        endEpochMillis: Long?,
    ): List<ExportRow>

    /**
     * 单账户流水（FR-06）：联查交易组展示语义类型与备注，并带出分类名称。
     * 按发生时间倒序；同一交易组内该账户只有一条分录。
     */
    @Query(
        """
        SELECT e.id AS entry_id,
               e.group_id AS group_id,
               g.semantic_type AS semantic_type,
               e.direction AS direction,
               e.amount_cents AS amount_cents,
               e.balance_after_cents AS balance_after_cents,
               e.occurred_at_epoch AS occurred_at_epoch,
               g.note AS note,
               g.sub_category_id AS sub_category_id,
               sc.name AS sub_category_name
        FROM ledger_entries e
        INNER JOIN transfer_groups g ON g.id = e.group_id
        LEFT JOIN sub_categories sc ON sc.id = g.sub_category_id
        WHERE e.account_id = :accountId
        ORDER BY e.occurred_at_epoch DESC, e.id DESC
        """,
    )
    fun observeByAccount(accountId: String): Flow<List<AccountEntryRow>>

    /**
     * 账户透视账户列表（FR-06.2）：每个账户最近一笔分录的发生时间。
     * 依赖 idx_entry_account_time 按账户聚合；无分录的账户不出现在结果中。
     */
    @Query(
        """
        SELECT account_id AS account_id,
               MAX(occurred_at_epoch) AS last_entry_at_epoch
        FROM ledger_entries
        GROUP BY account_id
        """,
    )
    fun observeLastEntryByAccount(): Flow<List<AccountLastEntryRow>>

    @Query("SELECT COUNT(*) FROM ledger_entries")
    suspend fun count(): Int

    /** 物理删除账户前的引用校验：是否有分录引用该账户。 */
    @Query("SELECT COUNT(*) FROM ledger_entries WHERE account_id = :accountId")
    suspend fun countByAccountId(accountId: String): Int

    @Query("DELETE FROM ledger_entries WHERE group_id = :groupId")
    suspend fun deleteByGroupId(groupId: String): Int
}
