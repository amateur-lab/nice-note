package com.nicenote.domain.usecase

import com.nicenote.domain.model.AccountDetail
import com.nicenote.domain.repository.AccountRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetAccountDetailUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
) {

    operator fun invoke(accountId: String): Flow<AccountDetail?> =
        accountRepository.observeAccountDetail(accountId)
}
