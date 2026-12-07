package lab.amateur.note.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import lab.amateur.note.data.local.entity.AccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {

    @Query("SELECT * FROM accounts ORDER BY created_at ASC")
    fun observeAll(): Flow<List<AccountEntity>>

    /** v2 备份导出：按启用优先、创建时间排序，保证输出顺序稳定。 */
    @Query("SELECT * FROM accounts ORDER BY enabled DESC, created_at ASC, id ASC")
    suspend fun getAll(): List<AccountEntity>

    @Update
    suspend fun update(account: AccountEntity): Int

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: String): AccountEntity?

    @Query("SELECT * FROM accounts WHERE id = :id")
    fun observeById(id: String): Flow<AccountEntity?>

    /**
     * BR-01：排除当前账户后，统计同名的未停用账户数量（改名/启用时查重）。
     */
    @Query("SELECT COUNT(*) FROM accounts WHERE name = :name AND enabled = 1 AND id != :id")
    suspend fun countOtherEnabledByName(name: String, id: String): Int

    @Query("SELECT balance_cents FROM accounts WHERE id = :accountId")
    suspend fun getBalanceCents(accountId: String): Long?

    /**
     * BR-01：统计同名的未停用账户数量，用于插入前查重。
     */
    @Query("SELECT COUNT(*) FROM accounts WHERE name = :name AND enabled = 1")
    suspend fun countEnabledByName(name: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: AccountEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(accounts: List<AccountEntity>)

    /** 物理删除账户；调用方须先确认无分录引用。 */
    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: String): Int

    /** v2 备份恢复前清空现有账户；调用方必须在空流水事务内执行。 */
    @Query("DELETE FROM accounts")
    suspend fun deleteAll(): Int

    /**
     * 编辑账户资料：余额/欠款、类型与创建时间不允许通过此入口修改。
     */
    @Query(
        """
        UPDATE accounts
        SET name = :name,
            credit_limit_cents = :creditLimitCents,
            billing_day = :billingDay,
            due_day = :dueDay,
            enabled = :enabled
        WHERE id = :id
        """,
    )
    suspend fun updateProfile(
        id: String,
        name: String,
        creditLimitCents: Long?,
        billingDay: Int?,
        dueDay: Int?,
        enabled: Boolean,
    ): Int

    /**
     * 资产类账户（借记卡/现金/投资）减少，带余额守卫。
     * 返回受影响行数，0 表示余额不足或账户类型不匹配。
     */
    @Query(
        """
        UPDATE accounts
        SET balance_cents = balance_cents - :amount
        WHERE id = :accountId
          AND type IN ('BANK_DEBIT', 'CASH', 'INVESTMENT')
          AND balance_cents >= :amount
        """,
    )
    suspend fun decreaseAssetBalance(accountId: String, amount: Long): Int

    /**
     * 资产类账户增加（收入/转入）。
     */
    @Query(
        """
        UPDATE accounts
        SET balance_cents = balance_cents + :amount
        WHERE id = :accountId
          AND type IN ('BANK_DEBIT', 'CASH', 'INVESTMENT')
        """,
    )
    suspend fun increaseAssetBalance(accountId: String, amount: Long): Int

    /**
     * 信用卡消费：欠款增加，带额度守卫。
     * 返回受影响行数，0 表示额度不足或账户类型不匹配。
     */
    @Query(
        """
        UPDATE accounts
        SET balance_cents = balance_cents + :amount
        WHERE id = :accountId
          AND type = 'CREDIT'
          AND balance_cents + :amount <= credit_limit_cents
        """,
    )
    suspend fun increaseCreditDebt(accountId: String, amount: Long): Int

    /**
     * 信用卡还款：欠款减少，带欠款守卫。
     */
    @Query(
        """
        UPDATE accounts
        SET balance_cents = balance_cents - :amount
        WHERE id = :accountId
          AND type = 'CREDIT'
          AND balance_cents >= :amount
        """,
    )
    suspend fun decreaseCreditDebt(accountId: String, amount: Long): Int
}
