package com.nicenote.data.transaction

import androidx.room.withTransaction
import com.nicenote.data.local.NiceNoteDatabase
import com.nicenote.data.local.dao.AccountDao
import com.nicenote.data.local.dao.LedgerEntryDao
import com.nicenote.data.local.dao.TransferGroupDao
import com.nicenote.data.local.entity.LedgerEntryEntity
import com.nicenote.data.local.entity.toEntity
import com.nicenote.domain.exception.CreditLimitExceededException
import com.nicenote.domain.exception.InsufficientBalanceException
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.TransferGroup
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 写操作统一入口（technical-design.md §4.1 / §4.2 / §4.3）。
 *
 * 所有写入在同一 Room 事务内完成；修改与删除都必须先反向应用旧分录，
 * 再写入新数据或删除交易组，任一步失败整笔回滚。
 */
@Singleton
class TransactionManager @Inject constructor(
    private val database: NiceNoteDatabase,
    private val accountDao: AccountDao,
    private val transferGroupDao: TransferGroupDao,
    private val ledgerEntryDao: LedgerEntryDao,
) {

    suspend fun recordGroup(
        group: TransferGroup,
        entries: List<LedgerEntryDraft>,
    ) {
        database.withTransaction {
            validate(group, entries)

            // 必须先更新余额并回读新值，再构造分录，否则 balanceAfterCents 为旧值
            val appliedEntries = entries.map { applyEntry(it) }
            insertGroupAndEntries(group, appliedEntries)
        }
    }

    suspend fun updateGroup(
        oldGroupId: String,
        newGroup: TransferGroup,
        newEntries: List<LedgerEntryDraft>,
    ) {
        require(newGroup.id == oldGroupId) { "修改交易组时 id 必须保持不变" }
        database.withTransaction {
            require(transferGroupDao.getById(oldGroupId) != null) {
                "交易组不存在：$oldGroupId"
            }
            validate(newGroup, newEntries)

            val oldEntries = ledgerEntryDao.getByGroupId(oldGroupId)

            // 1. 反向应用旧分录，恢复账户余额 / 信用卡欠款
            reverseAppliedEntries(oldEntries)
            // 2. 删除旧交易组及其分录
            ledgerEntryDao.deleteByGroupId(oldGroupId)
            transferGroupDao.deleteById(oldGroupId)
            // 3. 应用新分录并写入
            val appliedEntries = newEntries.map { applyEntry(it) }
            insertGroupAndEntries(newGroup, appliedEntries)
        }
    }

    suspend fun deleteGroup(groupId: String) {
        database.withTransaction {
            require(transferGroupDao.getById(groupId) != null) {
                "交易组不存在：$groupId"
            }
            val entries = ledgerEntryDao.getByGroupId(groupId)

            // 反向应用分录恢复余额后，再删除交易组与分录
            reverseAppliedEntries(entries)
            ledgerEntryDao.deleteByGroupId(groupId)
            transferGroupDao.deleteById(groupId)
        }
    }

    private fun validate(group: TransferGroup, entries: List<LedgerEntryDraft>) {
        require(group.id.isNotBlank()) { "交易组 id 不能为空" }
        require(entries.isNotEmpty()) { "交易组至少需要一条分录" }
        entries.forEach { entry ->
            require(entry.amountCents > 0) { "分录金额必须大于 0" }
        }
    }

    private suspend fun reverseAppliedEntries(entries: List<LedgerEntryEntity>) {
        entries.forEach { entry ->
            applyEntry(
                LedgerEntryDraft(
                    accountId = entry.accountId,
                    direction = entry.direction.reversed(),
                    amountCents = entry.amountCents,
                ),
            )
        }
    }

    private suspend fun insertGroupAndEntries(
        group: TransferGroup,
        appliedEntries: List<AppliedEntry>,
    ) {
        transferGroupDao.insert(group.toEntity())
        ledgerEntryDao.insertAll(
            appliedEntries.map { applied ->
                LedgerEntryEntity(
                    id = UUID.randomUUID().toString(),
                    groupId = group.id,
                    accountId = applied.accountId,
                    direction = applied.direction,
                    amountCents = applied.amountCents,
                    balanceAfterCents = applied.balanceAfterCents,
                    occurredAtEpoch = group.occurredAtEpoch,
                )
            },
        )
    }

    private suspend fun applyEntry(draft: LedgerEntryDraft): AppliedEntry {
        val account = accountDao.getById(draft.accountId)
            ?: throw IllegalArgumentException("账户不存在：${draft.accountId}")

        val updatedRows = when {
            account.type == AccountType.CREDIT && draft.direction == EntryDirection.CREDIT ->
                accountDao.increaseCreditDebt(account.id, draft.amountCents)

            account.type == AccountType.CREDIT ->
                accountDao.decreaseCreditDebt(account.id, draft.amountCents)

            draft.direction == EntryDirection.CREDIT ->
                accountDao.decreaseAssetBalance(account.id, draft.amountCents)

            else ->
                accountDao.increaseAssetBalance(account.id, draft.amountCents)
        }

        if (updatedRows == 0) {
            when {
                account.type == AccountType.CREDIT && draft.direction == EntryDirection.CREDIT ->
                    throw CreditLimitExceededException()

                account.type == AccountType.CREDIT && draft.direction == EntryDirection.DEBIT ->
                    throw InsufficientBalanceException("信用卡当前欠款不足")

                else ->
                    throw InsufficientBalanceException()
            }
        }

        val balanceAfterCents = accountDao.getBalanceCents(account.id)
            ?: throw IllegalStateException("账户余额读取失败：${account.id}")

        return AppliedEntry(
            accountId = account.id,
            direction = draft.direction,
            amountCents = draft.amountCents,
            balanceAfterCents = balanceAfterCents,
        )
    }

    private data class AppliedEntry(
        val accountId: String,
        val direction: EntryDirection,
        val amountCents: Long,
        val balanceAfterCents: Long,
    )
}
