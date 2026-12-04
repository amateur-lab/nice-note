package com.nicenote.data.transaction

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nicenote.data.local.NiceNoteDatabase
import com.nicenote.data.local.entity.AccountEntity
import com.nicenote.domain.exception.CreditLimitExceededException
import com.nicenote.domain.exception.InsufficientBalanceException
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TransferGroup
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransactionManagerTest {

    private lateinit var database: NiceNoteDatabase
    private lateinit var transactionManager: TransactionManager

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            NiceNoteDatabase::class.java,
        ).build()
        transactionManager = TransactionManager(
            database = database,
            accountDao = database.accountDao(),
            transferGroupDao = database.transferGroupDao(),
            ledgerEntryDao = database.ledgerEntryDao(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun recordExpense_deductsBalanceAndPersistsGroupWithEntry() = runBlocking {
        insertIcbcDebitAccount(balanceCents = 10_000L)
        val group = groupOf(
            id = "tg-expense-1",
            occurredAtEpoch = 1_000L,
            semanticType = SemanticType.EXPENSE,
            category = Category.EXPENSE,
        )

        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(
                    accountId = ACCOUNT_ID,
                    direction = EntryDirection.CREDIT,
                    amountCents = 3_500L,
                ),
            ),
        )

        val account = database.accountDao().getById(ACCOUNT_ID)
        assertEquals(6_500L, account?.balanceCents)
        assertNotNull(database.transferGroupDao().getById(group.id))

        val entries = database.ledgerEntryDao().getByGroupId(group.id)
        assertEquals(1, entries.size)
        val entry = entries.single()
        assertEquals(EntryDirection.CREDIT, entry.direction)
        assertEquals(3_500L, entry.amountCents)
        assertEquals(6_500L, entry.balanceAfterCents)
    }

    @Test
    fun recordExpense_withInsufficientBalance_throwsAndRollsBack() = runBlocking {
        insertIcbcDebitAccount(balanceCents = 1_000L)
        val group = groupOf(
            id = "tg-expense-2",
            occurredAtEpoch = 2_000L,
            semanticType = SemanticType.EXPENSE,
            category = Category.EXPENSE,
        )

        try {
            transactionManager.recordGroup(
                group = group,
                entries = listOf(
                    LedgerEntryDraft(
                        accountId = ACCOUNT_ID,
                        direction = EntryDirection.CREDIT,
                        amountCents = 2_000L,
                    ),
                ),
            )
            fail("余额不足时应抛出 InsufficientBalanceException")
        } catch (_: InsufficientBalanceException) {
            // 预期异常
        }

        // 余额未变，交易组与分录均未写入
        assertEquals(1_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(0, database.transferGroupDao().count())
        assertEquals(0, database.ledgerEntryDao().count())
    }

    @Test
    fun recordCreditCardExpense_withinLimit_increasesDebt() = runBlocking {
        insertCreditCard(debtCents = 480_000L, creditLimitCents = 500_000L)
        val group = groupOf(
            id = "tg-credit-1",
            occurredAtEpoch = 3_000L,
            semanticType = SemanticType.EXPENSE,
            category = Category.EXPENSE,
        )

        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(
                    accountId = CREDIT_CARD_ID,
                    direction = EntryDirection.CREDIT,
                    amountCents = 20_000L,
                ),
            ),
        )

        assertEquals(500_000L, database.accountDao().getById(CREDIT_CARD_ID)?.balanceCents)
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(500_000L, entry.balanceAfterCents)
    }

    @Test
    fun recordCreditCardExpense_exceedingLimit_throwsAndRollsBack() = runBlocking {
        insertCreditCard(debtCents = 480_000L, creditLimitCents = 500_000L)
        val group = groupOf(
            id = "tg-credit-2",
            occurredAtEpoch = 4_000L,
            semanticType = SemanticType.EXPENSE,
            category = Category.EXPENSE,
        )

        try {
            transactionManager.recordGroup(
                group = group,
                entries = listOf(
                    LedgerEntryDraft(
                        accountId = CREDIT_CARD_ID,
                        direction = EntryDirection.CREDIT,
                        amountCents = 30_000L,
                    ),
                ),
            )
            fail("超额度时应抛出 CreditLimitExceededException")
        } catch (_: CreditLimitExceededException) {
            // 预期异常
        }

        assertEquals(480_000L, database.accountDao().getById(CREDIT_CARD_ID)?.balanceCents)
        assertEquals(0, database.transferGroupDao().count())
        assertEquals(0, database.ledgerEntryDao().count())
    }

    @Test
    fun recordCreditCardRepayment_reducesPayerBalanceAndCardDebt() = runBlocking {
        insertIcbcDebitAccount(balanceCents = 10_000L)
        insertCreditCard(debtCents = 5_000L, creditLimitCents = 500_000L)
        val group = groupOf(
            id = "tg-repay-1",
            occurredAtEpoch = 5_000L,
            semanticType = SemanticType.CREDIT_CARD_REPAY,
            category = Category.CREDIT_CARD_REPAY,
        )

        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(
                    accountId = ACCOUNT_ID,
                    direction = EntryDirection.CREDIT,
                    amountCents = 3_000L,
                ),
                LedgerEntryDraft(
                    accountId = CREDIT_CARD_ID,
                    direction = EntryDirection.DEBIT,
                    amountCents = 3_000L,
                ),
            ),
        )

        assertEquals(7_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(2_000L, database.accountDao().getById(CREDIT_CARD_ID)?.balanceCents)
        assertEquals(2, database.ledgerEntryDao().getByGroupId(group.id).size)
    }

    private suspend fun insertIcbcDebitAccount(balanceCents: Long) {
        database.accountDao().insert(
            AccountEntity(
                id = ACCOUNT_ID,
                type = AccountType.BANK_DEBIT,
                name = "工商银行借记卡",
                balanceCents = balanceCents,
                creditLimitCents = null,
                billingDay = null,
                dueDay = null,
                enabled = true,
                createdAt = 0L,
            ),
        )
    }

    private suspend fun insertCreditCard(debtCents: Long, creditLimitCents: Long) {
        database.accountDao().insert(
            AccountEntity(
                id = CREDIT_CARD_ID,
                type = AccountType.CREDIT,
                name = "银行信用卡",
                balanceCents = debtCents,
                creditLimitCents = creditLimitCents,
                billingDay = 5,
                dueDay = 20,
                enabled = true,
                createdAt = 1L,
            ),
        )
    }

    private fun groupOf(
        id: String,
        occurredAtEpoch: Long,
        semanticType: SemanticType,
        category: Category,
    ) = TransferGroup(
        id = id,
        timestampText = "2026-12-05-10-30-00-01",
        occurredAtEpoch = occurredAtEpoch,
        semanticType = semanticType,
        category = category,
        subCategoryId = null,
        projectId = null,
        note = "",
        linkedGroupId = null,
    )

    private companion object {
        const val ACCOUNT_ID = "acc-icbc"
        const val CREDIT_CARD_ID = "acc-credit"
    }
}
