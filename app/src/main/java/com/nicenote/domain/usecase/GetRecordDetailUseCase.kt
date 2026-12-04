package com.nicenote.domain.usecase

import com.nicenote.domain.model.RecordDetail
import com.nicenote.domain.repository.TransactionRepository
import javax.inject.Inject

class GetRecordDetailUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(groupId: String): RecordDetail? =
        transactionRepository.getRecordDetail(groupId)
}
