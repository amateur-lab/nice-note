package com.nicenote.domain.repository

import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.TransferGroup

interface TransactionRepository {

    suspend fun recordGroup(group: TransferGroup, entries: List<LedgerEntryDraft>)
}
