package com.nicenote.data.repository

import com.nicenote.data.local.dao.TransferGroupDao
import com.nicenote.data.transaction.TransactionManager
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.RecentRecord
import com.nicenote.domain.model.TransferGroup
import com.nicenote.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class TransactionRepositoryImpl @Inject constructor(
    private val transactionManager: TransactionManager,
    private val transferGroupDao: TransferGroupDao,
) : TransactionRepository {

    override suspend fun recordGroup(group: TransferGroup, entries: List<LedgerEntryDraft>) {
        transactionManager.recordGroup(group, entries)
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
