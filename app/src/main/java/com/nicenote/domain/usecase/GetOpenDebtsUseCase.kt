package com.nicenote.domain.usecase

import com.nicenote.domain.model.DebtItem
import com.nicenote.domain.repository.DebtRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetOpenDebtsUseCase @Inject constructor(
    private val debtRepository: DebtRepository,
) {

    operator fun invoke(): Flow<List<DebtItem>> = debtRepository.observeOpenDebts()
}
