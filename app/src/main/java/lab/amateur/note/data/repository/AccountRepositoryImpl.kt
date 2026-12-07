package lab.amateur.note.data.repository

import androidx.room.withTransaction
import lab.amateur.note.data.local.NiceNoteDatabase
import lab.amateur.note.data.local.dao.AccountDao
import lab.amateur.note.data.local.dao.LedgerEntryDao
import lab.amateur.note.data.local.entity.toDomain
import lab.amateur.note.data.local.entity.toEntity
import lab.amateur.note.data.local.model.toDomainAccountEntry
import lab.amateur.note.domain.exception.DuplicateAccountNameException
import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.model.AccountDetail
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.repository.AccountRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class AccountRepositoryImpl @Inject constructor(
    private val accountDao: AccountDao,
    private val ledgerEntryDao: LedgerEntryDao,
    private val database: NiceNoteDatabase,
) : AccountRepository {

    override fun observeAccounts(): Flow<List<Account>> =
        accountDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeAccountDetail(accountId: String): Flow<AccountDetail?> =
        combine(
            accountDao.observeById(accountId),
            ledgerEntryDao.observeByAccount(accountId),
        ) { accountEntity, entryRows ->
            accountEntity?.let { entity ->
                AccountDetail(
                    account = entity.toDomain(),
                    entries = entryRows.map { row -> row.toDomainAccountEntry() },
                )
            }
        }

    override suspend fun addAccount(account: Account) {
        // BR-03：信用卡初始欠款不得超过额度；该约束在数据层再兜底一次。
        if (account.type == AccountType.CREDIT) {
            val limit = requireNotNull(account.creditLimitCents) {
                "信用卡额度不能为空"
            }
            require(account.balanceCents <= limit) {
                "信用卡初始欠款不能超过额度"
            }
        }
        // BR-01：账户名称在未停用账户中唯一。查重与插入必须在同一事务内完成，
        // 否则并发写入可能都通过查重。
        database.withTransaction {
            if (accountDao.countEnabledByName(account.name) > 0) {
                throw DuplicateAccountNameException(account.name)
            }
            accountDao.insert(account.toEntity())
        }
    }

    override suspend fun updateAccount(
        accountId: String,
        name: String,
        creditLimitCents: Long?,
        billingDay: Int?,
        dueDay: Int?,
        enabled: Boolean,
    ) {
        database.withTransaction {
            val existing = accountDao.getById(accountId)
                ?: throw IllegalArgumentException("账户不存在")
            val trimmed = name.trim()
            require(trimmed.isNotEmpty()) { "账户名称不能为空" }

            val isCredit = existing.type == AccountType.CREDIT
            if (isCredit) {
                require(creditLimitCents != null && creditLimitCents >= 0) {
                    "信用卡额度不能为空且不能为负"
                }
                require(creditLimitCents >= existing.balanceCents) {
                    "信用卡额度不能小于当前欠款"
                }
                require(billingDay != null && billingDay in 1..28) {
                    "账单日必须在 1-28 之间"
                }
                require(dueDay != null && dueDay in 1..28) {
                    "还款日必须在 1-28 之间"
                }
            }

            if (enabled && accountDao.countOtherEnabledByName(trimmed, accountId) > 0) {
                throw DuplicateAccountNameException(trimmed)
            }

            val updated = accountDao.updateProfile(
                id = accountId,
                name = trimmed,
                creditLimitCents = if (isCredit) creditLimitCents else null,
                billingDay = if (isCredit) billingDay else null,
                dueDay = if (isCredit) dueDay else null,
                enabled = enabled,
            )
            check(updated == 1) { "账户不存在" }
        }
    }

    override suspend fun deleteAccount(accountId: String): Boolean =
        database.withTransaction {
            // 有历史流水时为保证账单完整拒绝物理删除，用户应改用停用。
            if (ledgerEntryDao.countByAccountId(accountId) > 0) {
                return@withTransaction false
            }
            val deleted = accountDao.deleteById(accountId)
            check(deleted == 1) { "账户不存在" }
            true
        }
}
