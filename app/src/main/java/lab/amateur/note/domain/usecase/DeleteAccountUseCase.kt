package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.repository.AccountRepository
import javax.inject.Inject

class DeleteAccountUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
) {

    /**
     * 物理删除账户。
     *
     * @return false 表示该账户已有分录引用，未删除。
     */
    suspend operator fun invoke(accountId: String): Boolean =
        accountRepository.deleteAccount(accountId)
}
