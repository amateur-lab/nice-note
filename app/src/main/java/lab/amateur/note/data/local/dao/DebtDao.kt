package lab.amateur.note.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import lab.amateur.note.data.local.entity.DebtEntity
import lab.amateur.note.data.local.model.DebtTotalsRow
import lab.amateur.note.data.local.model.OpenDebtRow
import lab.amateur.note.domain.model.DebtDirection
import kotlinx.coroutines.flow.Flow

@Dao
interface DebtDao {

    @Insert
    suspend fun insert(debt: DebtEntity)

    @Insert
    suspend fun insertAll(debts: List<DebtEntity>)

    /** v2 备份快照：全部债务，按借出/借入交易组排序。 */
    @Query("SELECT * FROM debts ORDER BY issue_group_id ASC, id ASC")
    suspend fun getAll(): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE id = :id")
    suspend fun getById(id: String): DebtEntity?

    @Query("SELECT * FROM debts WHERE issue_group_id = :issueGroupId LIMIT 1")
    suspend fun getByIssueGroupId(issueGroupId: String): DebtEntity?

    /**
     * CSV 导入的兜底匹配：linked_group_id 缺失时，按往来对象 + 债务方向找未结清债务。
     * 返回列表供调用方检测歧义；多于一笔时拒绝导入，避免冲减到错误债务。
     */
    @Query(
        """
        SELECT d.* FROM debts d
        INNER JOIN counterparties c ON c.id = d.counterparty_id
        WHERE c.name = :name
          AND d.direction = :direction
          AND d.status = 'OPEN'
          AND d.settled_cents < d.principal_cents
        ORDER BY d.due_date_epoch IS NULL, d.due_date_epoch ASC, d.issue_group_id ASC
        """,
    )
    suspend fun getOpenDebtsByCounterpartyName(
        name: String,
        direction: DebtDirection,
    ): List<DebtEntity>

    /** CSV 导入按事件重放已结清金额，不再走 settle 的业务上限守卫。 */
    @Update
    suspend fun update(debt: DebtEntity): Int

    @Query("SELECT COUNT(*) FROM debts")
    suspend fun count(): Int

    @Query("DELETE FROM debts WHERE id = :id")
    suspend fun deleteById(id: String): Int

    /**
     * 冲减未结清金额（BR-06）：只允许 OPEN 且冲减后不超过本金。
     * 返回受影响行数，0 表示已结清或金额超限。
     */
    @Query(
        """
        UPDATE debts
        SET settled_cents = settled_cents + :amount,
            status = CASE
                WHEN settled_cents + :amount >= principal_cents THEN 'SETTLED'
                ELSE 'OPEN'
            END
        WHERE id = :debtId
          AND direction = :direction
          AND status = 'OPEN'
          AND settled_cents + :amount <= principal_cents
        """,
    )
    suspend fun settle(
        debtId: String,
        direction: DebtDirection,
        amount: Long,
    ): Int

    /**
     * 回滚一笔冲减（修改/删除收款、还款时使用），状态恢复为 OPEN。
     */
    @Query(
        """
        UPDATE debts
        SET settled_cents = settled_cents - :amount,
            status = 'OPEN'
        WHERE id = :debtId
          AND settled_cents >= :amount
        """,
    )
    suspend fun unsettle(debtId: String, amount: Long): Int

    /**
     * 更新借出/借入债务的往来对象、本金、到期日与备注，并按已结清金额重算状态。
     * 守卫 settled_cents <= :principalCents，防止本金低于已结清金额（BR-06）。
     */
    @Query(
        """
        UPDATE debts
        SET counterparty_id = :counterpartyId,
            principal_cents = :principalCents,
            due_date_epoch = :dueDateEpoch,
            note = :note,
            status = CASE
                WHEN settled_cents >= :principalCents THEN 'SETTLED'
                ELSE 'OPEN'
            END
        WHERE id = :debtId
          AND settled_cents <= :principalCents
        """,
    )
    suspend fun updateIssuedDebt(
        debtId: String,
        counterpartyId: String,
        principalCents: Long,
        dueDateEpoch: Long?,
        note: String,
    ): Int

    /**
     * 透视卡片：按方向聚合未结清余额与笔数。
     */
    @Query(
        """
        SELECT direction AS direction,
               SUM(principal_cents - settled_cents) AS total_cents,
               COUNT(*) AS debt_count
        FROM debts
        WHERE status = 'OPEN' AND principal_cents > settled_cents
        GROUP BY direction
        """,
    )
    fun observeOpenTotals(): Flow<List<DebtTotalsRow>>

    /**
     * 收款/还款下拉：当前未结清债务，按到期日（无到期日置后）与往来对象名称排序。
     */
    @Query(
        """
        SELECT d.id AS id,
               d.issue_group_id AS issue_group_id,
               d.counterparty_id AS counterparty_id,
               c.name AS counterparty_name,
               d.direction AS direction,
               d.principal_cents AS principal_cents,
               d.settled_cents AS settled_cents,
               d.due_date_epoch AS due_date_epoch
        FROM debts d
        INNER JOIN counterparties c ON c.id = d.counterparty_id
        WHERE d.status = 'OPEN' AND d.principal_cents > d.settled_cents
        ORDER BY d.due_date_epoch IS NULL, d.due_date_epoch ASC, c.name ASC
        """,
    )
    fun observeOpenDebts(): Flow<List<OpenDebtRow>>
}
