package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.DebtItem
import lab.amateur.note.domain.repository.DebtRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetOpenDebtsUseCase @Inject constructor(
    private val debtRepository: DebtRepository,
) {

    operator fun invoke(): Flow<List<DebtItem>> = debtRepository.observeOpenDebts()
}
