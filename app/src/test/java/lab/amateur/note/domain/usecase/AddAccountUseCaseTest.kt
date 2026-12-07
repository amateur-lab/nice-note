package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.model.AccountDetail
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.repository.AccountRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AddAccountUseCaseTest {

    @Test
    fun `credit card initial debt above limit is rejected`() {
        val repository = RecordingAccountRepository()

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                AddAccountUseCase(repository)(
                    name = "信用卡",
                    type = AccountType.CREDIT,
                    initialBalanceCents = 500_000L,
                    creditLimitCents = 100_000L,
                    billingDay = 5,
                    dueDay = 20,
                )
            }
        }

        assertNull(repository.added)
    }

    @Test
    fun `credit card initial debt equal to limit is accepted`() = runBlocking {
        val repository = RecordingAccountRepository()

        AddAccountUseCase(repository)(
            name = "信用卡",
            type = AccountType.CREDIT,
            initialBalanceCents = 100_000L,
            creditLimitCents = 100_000L,
            billingDay = 5,
            dueDay = 20,
        )

        assertNotNull(repository.added)
        assertEquals(100_000L, repository.added?.balanceCents)
        assertEquals(100_000L, repository.added?.creditLimitCents)
    }

    private class RecordingAccountRepository : AccountRepository {
        var added: Account? = null

        override fun observeAccounts(): Flow<List<Account>> = flowOf(emptyList<Account>())

        override fun observeAccountDetail(accountId: String): Flow<AccountDetail?> =
            flowOf<AccountDetail?>(null)

        override suspend fun addAccount(account: Account) {
            added = account
        }

        override suspend fun updateAccount(
            accountId: String,
            name: String,
            creditLimitCents: Long?,
            billingDay: Int?,
            dueDay: Int?,
            enabled: Boolean,
        ) = Unit

        override suspend fun deleteAccount(accountId: String): Boolean = false
    }
}
