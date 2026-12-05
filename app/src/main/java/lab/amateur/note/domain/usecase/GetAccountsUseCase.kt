package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.repository.AccountRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetAccountsUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
) {

    operator fun invoke(): Flow<List<Account>> = accountRepository.observeAccounts()
}
