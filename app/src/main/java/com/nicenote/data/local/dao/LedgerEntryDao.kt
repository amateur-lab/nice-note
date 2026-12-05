package com.nicenote.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.nicenote.data.local.entity.LedgerEntryEntity
import com.nicenote.data.local.model.AccountEntryRow
import com.nicenote.data.local.model.ExportRow
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerEntryDao {

    @Insert
    suspend fun insertAll(entries: List<LedgerEntryEntity>)

    @Query("SELECT * FROM ledger_entries WHERE group_id = :groupId ORDER BY id ASC")
    suspend fun getByGroupId(groupId: String): List<LedgerEntryEntity>

    /**
     * CSV 导出：查询时间范围内（按交易组时间过滤）的全部分录，联表带出账户与交易组信息。
     * startEpochMillis / endEpochMillis 为 null 表示该端不设限；排序遵循 technical-design.md §7：
     * occurred_at_epoch ASC, group_id, entry_id。
     *
     * 借出/借入带出约定还款日与往来对象；收款/还款通过 linked_group_id 带出原债务往来对象，
     * 供导入时按 linked_group_id 或 counterparty 重放债务。projectName 供导入按名称去重。
     */
    @Query(
        """
        SELECT e.group_id AS group_id,
               g.timestamp_text AS timestamp_text,
               g.semantic_type AS semantic_type,
               a.name AS account_name,
               a.type AS account_type,
               e.direction AS direction,
               e.amount_cents AS amount_cents,
               g.category AS category,
               g.sub_category_id AS sub_category_id,
               g.project_id AS project_id,
               p.name AS project_name,
               g.note AS note,
               CASE
                   WHEN g.semantic_type IN ('DEBT_LEND', 'DEBT_BORROW')
                       THEN c_issue.name
                   WHEN g.semantic_type IN ('DEBT_RECEIVE', 'DEBT_REPAY')
                       THEN c_settle.name
                   ELSE NULL
               END AS counterparty_name,
               g.linked_group_id AS linked_group_id,
               e.balance_after_cents AS balance_after_cents,
               CASE
                   WHEN g.semantic_type IN ('DEBT_LEND', 'DEBT_BORROW')
                       THEN d_issue.due_date_epoch
                   ELSE NULL
               END AS due_date_epoch
        FROM ledger_entries e
        INNER JOIN transfer_groups g ON g.id = e.group_id
        INNER JOIN accounts a ON a.id = e.account_id
        LEFT JOIN projects p ON p.id = g.project_id
        LEFT JOIN debts d_issue ON d_issue.issue_group_id = g.id
        LEFT JOIN counterparties c_issue ON c_issue.id = d_issue.counterparty_id
        LEFT JOIN debts d_settle ON d_settle.issue_group_id = g.linked_group_id
        LEFT JOIN counterparties c_settle ON c_settle.id = d_settle.counterparty_id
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

    @Query("SELECT COUNT(*) FROM ledger_entries")
    suspend fun count(): Int

    @Query("DELETE FROM ledger_entries WHERE group_id = :groupId")
    suspend fun deleteByGroupId(groupId: String): Int
}
