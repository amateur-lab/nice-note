package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.repository.AccountRepository
import javax.inject.Inject

class UpdateAccountUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
) {

    suspend operator fun invoke(
        accountId: String,
        name: String,
        creditLimitCents: Long?,
        billingDay: Int?,
        dueDay: Int?,
        enabled: Boolean,
    ) {
        require(name.isNotBlank()) { "账户名称不能为空" }
        accountRepository.updateAccount(
            accountId = accountId,
            name = name.trim(),
            creditLimitCents = creditLimitCents,
            billingDay = billingDay,
            dueDay = dueDay,
            enabled = enabled,
        )
    }
}
