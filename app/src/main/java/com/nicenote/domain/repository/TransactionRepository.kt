package com.nicenote.domain.repository

import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.RecentRecord
import com.nicenote.domain.model.TransferGroup
import kotlinx.coroutines.flow.Flow

interface TransactionRepository {

    suspend fun recordGroup(group: TransferGroup, entries: List<LedgerEntryDraft>)

    fun observeRecentRecords(limit: Int): Flow<List<RecentRecord>>
}
