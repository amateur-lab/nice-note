package com.nicenote.domain.usecase

import com.nicenote.domain.model.RecentRecord
import com.nicenote.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetRecentRecordsUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    operator fun invoke(limit: Int = 20): Flow<List<RecentRecord>> =
        transactionRepository.observeRecentRecords(limit)
}
