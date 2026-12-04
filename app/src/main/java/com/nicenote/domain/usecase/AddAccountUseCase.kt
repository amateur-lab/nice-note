package com.nicenote.domain.usecase

import com.nicenote.domain.model.Account
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.repository.AccountRepository
import java.util.UUID
import javax.inject.Inject

class AddAccountUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
) {

    suspend operator fun invoke(
        name: String,
        type: AccountType,
        initialBalanceCents: Long,
    ) {
        require(name.isNotBlank()) { "账户名称不能为空" }
        require(initialBalanceCents >= 0) { "初始余额不能为负" }

        val account = Account(
            id = UUID.randomUUID().toString(),
            type = type,
            name = name.trim(),
            balanceCents = initialBalanceCents,
            creditLimitCents = null,
            billingDay = null,
            dueDay = null,
            enabled = true,
            createdAt = System.currentTimeMillis(),
        )
        accountRepository.addAccount(account)
    }
}
