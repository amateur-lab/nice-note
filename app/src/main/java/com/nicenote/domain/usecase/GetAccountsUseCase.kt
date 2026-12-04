package com.nicenote.domain.usecase

import com.nicenote.domain.model.Account
import com.nicenote.domain.repository.AccountRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetAccountsUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
) {

    operator fun invoke(): Flow<List<Account>> = accountRepository.observeAccounts()
}
