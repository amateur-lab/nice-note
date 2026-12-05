package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.repository.AccountRepository
import java.util.UUID
import javax.inject.Inject

class AddAccountUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
) {

    suspend operator fun invoke(
        name: String,
        type: AccountType,
        initialBalanceCents: Long,
        creditLimitCents: Long? = null,
        billingDay: Int? = null,
        dueDay: Int? = null,
    ) {
        require(name.isNotBlank()) { "账户名称不能为空" }
        require(initialBalanceCents >= 0) { "初始余额不能为负" }

        val isCreditCard = type == AccountType.CREDIT
        if (isCreditCard) {
            val limit = requireNotNull(creditLimitCents) {
                "信用卡额度不能为空且不能为负"
            }
            require(limit >= 0) { "信用卡额度不能为空且不能为负" }
            // BR-03：信用卡欠款不得超过额度，初始欠款同样受约束。
            require(initialBalanceCents <= limit) {
                "信用卡初始欠款不能超过额度"
            }
            require(billingDay != null && billingDay in 1..28) {
                "账单日必须在 1-28 之间"
            }
            require(dueDay != null && dueDay in 1..28) {
                "还款日必须在 1-28 之间"
            }
        }

        val account = Account(
            id = UUID.randomUUID().toString(),
            type = type,
            name = name.trim(),
            balanceCents = initialBalanceCents,
            creditLimitCents = if (isCreditCard) creditLimitCents else null,
            billingDay = if (isCreditCard) billingDay else null,
            dueDay = if (isCreditCard) dueDay else null,
            enabled = true,
            createdAt = System.currentTimeMillis(),
        )
        accountRepository.addAccount(account)
    }
}
