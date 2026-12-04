package com.nicenote.data.repository

import com.nicenote.data.local.dao.LedgerEntryDao
import com.nicenote.data.local.dao.TransferGroupDao
import com.nicenote.data.transaction.TransactionManager
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.RecentRecord
import com.nicenote.domain.model.RecordDetail
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TransferGroup
import com.nicenote.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class TransactionRepositoryImpl @Inject constructor(
    private val transactionManager: TransactionManager,
    private val transferGroupDao: TransferGroupDao,
    private val ledgerEntryDao: LedgerEntryDao,
) : TransactionRepository {

    override suspend fun recordGroup(group: TransferGroup, entries: List<LedgerEntryDraft>) {
        transactionManager.recordGroup(group, entries)
    }

    override suspend fun updateGroup(
        oldGroupId: String,
        newGroup: TransferGroup,
        entries: List<LedgerEntryDraft>,
    ) {
        transactionManager.updateGroup(oldGroupId, newGroup, entries)
    }

    override suspend fun deleteGroup(groupId: String) {
        transactionManager.deleteGroup(groupId)
    }

    override suspend fun getRecordDetail(groupId: String): RecordDetail? {
        val group = transferGroupDao.getById(groupId) ?: return null
        val entries = ledgerEntryDao.getByGroupId(groupId)
        if (entries.isEmpty()) return null

        val (accountId, targetAccountId) = when (group.semanticType) {
            SemanticType.CREDIT_CARD_REPAY -> {
                val payer = entries.firstOrNull {
                    it.direction == EntryDirection.CREDIT
                } ?: return null
                val card = entries.firstOrNull {
                    it.direction == EntryDirection.DEBIT
                } ?: return null
                payer.accountId to card.accountId
            }

            SemanticType.EXPENSE, SemanticType.INCOME -> {
                val entry = entries.firstOrNull() ?: return null
                entry.accountId to null
            }

            else -> return null
        }

        return RecordDetail(
            groupId = group.id,
            timestampText = group.timestampText,
            occurredAtEpoch = group.occurredAtEpoch,
            semanticType = group.semanticType,
            subCategoryId = group.subCategoryId,
            projectId = group.projectId,
            linkedGroupId = group.linkedGroupId,
            note = group.note,
            amountCents = entries.maxOf { it.amountCents },
            accountId = accountId,
            targetAccountId = targetAccountId,
        )
    }

    override fun observeRecentRecords(limit: Int): Flow<List<RecentRecord>> =
        transferGroupDao.observeRecent(limit).map { rows ->
            rows.map { row ->
                RecentRecord(
                    id = row.id,
                    semanticType = row.semanticType,
                    category = row.category,
                    subCategoryId = row.subCategoryId,
                    note = row.note,
                    occurredAtEpoch = row.occurredAtEpoch,
                    amountCents = row.amountCents,
                    accountNames = row.accountNames
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() },
                )
            }
        }
}
