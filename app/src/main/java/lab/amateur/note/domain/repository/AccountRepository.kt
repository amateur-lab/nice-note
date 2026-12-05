package lab.amateur.note.domain.repository

import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.model.AccountDetail
import kotlinx.coroutines.flow.Flow

interface AccountRepository {

    fun observeAccounts(): Flow<List<Account>>

    /** 账户详情 + 单账户流水；账户不存在时返回 null。 */
    fun observeAccountDetail(accountId: String): Flow<AccountDetail?>

    suspend fun addAccount(account: Account)

    /**
     * 更新账户资料：名称、信用卡额度/账单日/还款日、启用状态。
     * 余额、类型与创建时间不可修改；BR-01 在事务内校验。
     */
    suspend fun updateAccount(
        accountId: String,
        name: String,
        creditLimitCents: Long?,
        billingDay: Int?,
        dueDay: Int?,
        enabled: Boolean,
    )
}
