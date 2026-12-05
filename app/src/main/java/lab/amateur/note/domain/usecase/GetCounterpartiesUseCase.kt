package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.Counterparty
import lab.amateur.note.domain.repository.DebtRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetCounterpartiesUseCase @Inject constructor(
    private val debtRepository: DebtRepository,
) {

    operator fun invoke(): Flow<List<Counterparty>> =
        debtRepository.observeCounterparties()
}
