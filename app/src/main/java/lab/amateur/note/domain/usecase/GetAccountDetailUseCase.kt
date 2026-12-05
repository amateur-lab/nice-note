package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.AccountDetail
import lab.amateur.note.domain.repository.AccountRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetAccountDetailUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
) {

    operator fun invoke(accountId: String): Flow<AccountDetail?> =
        accountRepository.observeAccountDetail(accountId)
}
