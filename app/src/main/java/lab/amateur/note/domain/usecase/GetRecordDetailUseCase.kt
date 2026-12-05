package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.RecordDetail
import lab.amateur.note.domain.repository.TransactionRepository
import javax.inject.Inject

class GetRecordDetailUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(groupId: String): RecordDetail? =
        transactionRepository.getRecordDetail(groupId)
}
