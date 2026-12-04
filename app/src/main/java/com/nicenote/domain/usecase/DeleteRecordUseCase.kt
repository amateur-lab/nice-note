package com.nicenote.domain.usecase

import com.nicenote.domain.repository.TransactionRepository
import javax.inject.Inject

class DeleteRecordUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(groupId: String) {
        transactionRepository.deleteGroup(groupId)
    }
}
