package com.nicenote.domain.usecase

import com.nicenote.domain.model.Counterparty
import com.nicenote.domain.repository.DebtRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetCounterpartiesUseCase @Inject constructor(
    private val debtRepository: DebtRepository,
) {

    operator fun invoke(): Flow<List<Counterparty>> =
        debtRepository.observeCounterparties()
}
