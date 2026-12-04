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
 * 写操作统一入口（technical-design.md §4.1 / §4.2）。
 *
 * 一次交易组写入在同一 Room 事务内完成：
 * 校验 -> 原子更新余额并回读新余额 -> 插入交易组 -> 插入分录（写入 balanceAfterCents）。
 * 任一步失败（余额不足、额度不足等）整笔回滚。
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
    }

    private fun validate(group: TransferGroup, entries: List<LedgerEntryDraft>) {
        require(group.id.isNotBlank()) { "交易组 id 不能为空" }
        require(entries.isNotEmpty()) { "交易组至少需要一条分录" }
        entries.forEach { entry ->
            require(entry.amountCents > 0) { "分录金额必须大于 0" }
        }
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
                    throw InsufficientBalanceException("还款金额超过信用卡当前欠款")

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
