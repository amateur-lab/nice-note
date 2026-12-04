package com.nicenote.data.repository

import com.nicenote.data.transaction.TransactionManager
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.TransferGroup
import com.nicenote.domain.repository.TransactionRepository
import javax.inject.Inject

class TransactionRepositoryImpl @Inject constructor(
    private val transactionManager: TransactionManager,
) : TransactionRepository {

    override suspend fun recordGroup(group: TransferGroup, entries: List<LedgerEntryDraft>) {
        transactionManager.recordGroup(group, entries)
    }
}
