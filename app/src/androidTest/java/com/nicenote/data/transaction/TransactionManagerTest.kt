package com.nicenote.data.transaction

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nicenote.data.local.NiceNoteDatabase
import com.nicenote.data.local.entity.AccountEntity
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
        val group = expenseGroup(id = "tg-expense-1", occurredAtEpoch = 1_000L)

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
        val group = expenseGroup(id = "tg-expense-2", occurredAtEpoch = 2_000L)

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

    private fun expenseGroup(id: String, occurredAtEpoch: Long) = TransferGroup(
        id = id,
        timestampText = "2026-12-05-10-30-00-01",
        occurredAtEpoch = occurredAtEpoch,
        semanticType = SemanticType.EXPENSE,
        category = Category.EXPENSE,
        subCategoryId = null,
        projectId = null,
        note = "午饭",
        linkedGroupId = null,
    )

    private companion object {
        const val ACCOUNT_ID = "acc-icbc"
    }
}
