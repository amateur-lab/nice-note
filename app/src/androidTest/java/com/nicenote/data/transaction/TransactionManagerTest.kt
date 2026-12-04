package com.nicenote.data.transaction

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nicenote.data.local.NiceNoteDatabase
import com.nicenote.data.local.entity.AccountEntity
import com.nicenote.domain.exception.CreditLimitExceededException
import com.nicenote.domain.exception.InsufficientBalanceException
import com.nicenote.domain.exception.InsufficientHoldingException
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.InvestmentTradeDraft
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TradeSide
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
            investmentPositionDao = database.investmentPositionDao(),
            investmentTradeDao = database.investmentTradeDao(),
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

    @Test
    fun updateExpense_reversesOldAndAppliesNewAmount() = runBlocking {
        insertIcbcDebitAccount(balanceCents = 10_000L)
        val group = groupOf(
            id = "tg-update-1",
            occurredAtEpoch = 6_000L,
            semanticType = SemanticType.EXPENSE,
            category = Category.EXPENSE,
        )
        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 3_500L),
            ),
        )
        assertEquals(6_500L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)

        transactionManager.updateGroup(
            oldGroupId = group.id,
            newGroup = group.copy(note = "修改后"),
            newEntries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 2_000L),
            ),
        )

        assertEquals(8_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(1, database.transferGroupDao().count())
        assertEquals("修改后", database.transferGroupDao().getById(group.id)?.note)
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(2_000L, entry.amountCents)
        assertEquals(8_000L, entry.balanceAfterCents)
    }

    @Test
    fun updateExpense_newAmountExceedsBalance_rollsBackKeepingOldRecord() = runBlocking {
        insertIcbcDebitAccount(balanceCents = 10_000L)
        val group = groupOf(
            id = "tg-update-2",
            occurredAtEpoch = 7_000L,
            semanticType = SemanticType.EXPENSE,
            category = Category.EXPENSE,
        )
        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 3_500L),
            ),
        )

        try {
            transactionManager.updateGroup(
                oldGroupId = group.id,
                newGroup = group,
                newEntries = listOf(
                    LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 20_000L),
                ),
            )
            fail("新金额超过回滚后的余额，应抛出 InsufficientBalanceException")
        } catch (_: InsufficientBalanceException) {
            // 预期异常
        }

        assertEquals(6_500L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(1, database.transferGroupDao().count())
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(3_500L, entry.amountCents)
    }

    @Test
    fun updateRepayment_reversesAndReappliesBothAccounts() = runBlocking {
        insertIcbcDebitAccount(balanceCents = 10_000L)
        insertCreditCard(debtCents = 5_000L, creditLimitCents = 500_000L)
        val group = groupOf(
            id = "tg-repay-update",
            occurredAtEpoch = 8_000L,
            semanticType = SemanticType.CREDIT_CARD_REPAY,
            category = Category.CREDIT_CARD_REPAY,
        )
        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 3_000L),
                LedgerEntryDraft(CREDIT_CARD_ID, EntryDirection.DEBIT, 3_000L),
            ),
        )
        // 回滚后：付款账户 10_000，信用卡欠款 5_000；再应用 4_000
        transactionManager.updateGroup(
            oldGroupId = group.id,
            newGroup = group,
            newEntries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 4_000L),
                LedgerEntryDraft(CREDIT_CARD_ID, EntryDirection.DEBIT, 4_000L),
            ),
        )

        assertEquals(6_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(1_000L, database.accountDao().getById(CREDIT_CARD_ID)?.balanceCents)
        assertEquals(2, database.ledgerEntryDao().getByGroupId(group.id).size)
    }

    @Test
    fun deleteExpense_restoresBalanceAndRemovesGroup() = runBlocking {
        insertIcbcDebitAccount(balanceCents = 10_000L)
        val group = groupOf(
            id = "tg-delete-1",
            occurredAtEpoch = 9_000L,
            semanticType = SemanticType.EXPENSE,
            category = Category.EXPENSE,
        )
        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 3_500L),
            ),
        )

        transactionManager.deleteGroup(group.id)

        assertEquals(10_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(0, database.transferGroupDao().count())
        assertEquals(0, database.ledgerEntryDao().count())
    }

    @Test
    fun deleteIncome_insufficientForReversal_keepsRecord() = runBlocking {
        insertIcbcDebitAccount(balanceCents = 0L)
        val income = groupOf(
            id = "tg-income-delete",
            occurredAtEpoch = 10_000L,
            semanticType = SemanticType.INCOME,
            category = Category.INCOME,
        )
        transactionManager.recordGroup(
            group = income,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 5_000L),
            ),
        )
        val expense = groupOf(
            id = "tg-expense-after-income",
            occurredAtEpoch = 11_000L,
            semanticType = SemanticType.EXPENSE,
            category = Category.EXPENSE,
        )
        transactionManager.recordGroup(
            group = expense,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 4_000L),
            ),
        )

        try {
            // 回滚收入需要扣减 5_000，但余额只剩 1_000
            transactionManager.deleteGroup(income.id)
            fail("回滚余额不足时应抛出 InsufficientBalanceException")
        } catch (_: InsufficientBalanceException) {
            // 预期异常
        }

        assertEquals(1_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(2, database.transferGroupDao().count())
        assertEquals(2, database.ledgerEntryDao().count())
    }

    @Test
    fun recordTransfer_movesBalanceAndWritesTwoEntries() = runBlocking {
        insertIcbcDebitAccount(balanceCents = 10_000L)
        insertSecondDebitAccount(balanceCents = 2_000L)
        val group = groupOf(
            id = "tg-transfer-1",
            occurredAtEpoch = 20_000L,
            semanticType = SemanticType.TRANSFER,
            category = Category.TRANSFER,
        )

        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 3_000L),
                LedgerEntryDraft(SECOND_ACCOUNT_ID, EntryDirection.DEBIT, 3_000L),
            ),
        )

        assertEquals(7_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(5_000L, database.accountDao().getById(SECOND_ACCOUNT_ID)?.balanceCents)
        val entries = database.ledgerEntryDao().getByGroupId(group.id)
        assertEquals(2, entries.size)
        assertEquals(1, entries.count { it.direction == EntryDirection.CREDIT })
        assertEquals(1, entries.count { it.direction == EntryDirection.DEBIT })
    }

    @Test
    fun recordTransfer_insufficientSourceBalance_rollsBack() = runBlocking {
        insertIcbcDebitAccount(balanceCents = 1_000L)
        insertSecondDebitAccount(balanceCents = 0L)
        val group = groupOf(
            id = "tg-transfer-fail",
            occurredAtEpoch = 20_500L,
            semanticType = SemanticType.TRANSFER,
            category = Category.TRANSFER,
        )

        try {
            transactionManager.recordGroup(
                group = group,
                entries = listOf(
                    LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 2_000L),
                    LedgerEntryDraft(SECOND_ACCOUNT_ID, EntryDirection.DEBIT, 2_000L),
                ),
            )
            fail("转出余额不足时应抛出 InsufficientBalanceException")
        } catch (_: InsufficientBalanceException) {
            // 预期异常
        }

        assertEquals(1_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(0L, database.accountDao().getById(SECOND_ACCOUNT_ID)?.balanceCents)
        assertEquals(0, database.transferGroupDao().count())
        assertEquals(0, database.ledgerEntryDao().count())
    }

    @Test
    fun recordTransfer_withCreditCard_participantIsRejected() = runBlocking {
        insertIcbcDebitAccount(balanceCents = 10_000L)
        insertCreditCard(debtCents = 5_000L, creditLimitCents = 500_000L)
        val group = groupOf(
            id = "tg-transfer-credit",
            occurredAtEpoch = 21_000L,
            semanticType = SemanticType.TRANSFER,
            category = Category.TRANSFER,
        )

        try {
            transactionManager.recordGroup(
                group = group,
                entries = listOf(
                    LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 1_000L),
                    LedgerEntryDraft(CREDIT_CARD_ID, EntryDirection.DEBIT, 1_000L),
                ),
            )
            fail("信用卡参与转账时应被拒绝")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertEquals(10_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(5_000L, database.accountDao().getById(CREDIT_CARD_ID)?.balanceCents)
        assertEquals(0, database.transferGroupDao().count())
    }

    @Test
    fun recordInvestTransfer_movesCashAndKeepsTotalAssets() = runBlocking {
        insertIcbcDebitAccount(balanceCents = 10_000L)
        insertInvestmentAccount(balanceCents = 1_000L)
        val group = groupOf(
            id = "tg-invest-transfer",
            occurredAtEpoch = 22_000L,
            semanticType = SemanticType.INVEST_TRANSFER,
            category = Category.INVEST_TRANSFER,
        )

        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 2_000L),
                LedgerEntryDraft(INVESTMENT_ACCOUNT_ID, EntryDirection.DEBIT, 2_000L),
            ),
        )

        assertEquals(8_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(3_000L, database.accountDao().getById(INVESTMENT_ACCOUNT_ID)?.balanceCents)
        assertEquals(2, database.ledgerEntryDao().getByGroupId(group.id).size)
        assertEquals(0, database.investmentPositionDao().count())
    }

    @Test
    fun recordInvestBuy_deductsCashAndCreatesPositionAndTrade() = runBlocking {
        insertInvestmentAccount(balanceCents = 10_000L)
        val group = groupOf(
            id = "tg-invest-buy",
            occurredAtEpoch = 23_000L,
            semanticType = SemanticType.INVEST_TRADE,
            category = Category.INVEST_TRADE,
        )

        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(INVESTMENT_ACCOUNT_ID, EntryDirection.CREDIT, 1_000L),
            ),
            positionTrade = InvestmentTradeDraft(
                accountId = INVESTMENT_ACCOUNT_ID,
                symbol = "BYD",
                side = TradeSide.BUY,
                quantityMilli = 1_000L,
                unitPriceCents = 1_000L,
                amountCents = 1_000L,
            ),
        )

        assertEquals(9_000L, database.accountDao().getById(INVESTMENT_ACCOUNT_ID)?.balanceCents)
        val position = database.investmentPositionDao()
            .getByAccountAndSymbol(INVESTMENT_ACCOUNT_ID, "BYD")
        assertNotNull(position)
        assertEquals(1_000L, position?.quantityMilli)
        assertEquals(1_000L, position?.costCents)
        assertEquals(1_000L, position?.marketValueCents)
        assertEquals(0L, position?.realizedPnlCents)
        assertEquals(1, database.investmentTradeDao().count())
    }

    @Test
    fun recordInvestBuy_insufficientCash_rollsBackPosition() = runBlocking {
        insertInvestmentAccount(balanceCents = 500L)
        val group = groupOf(
            id = "tg-invest-buy-fail",
            occurredAtEpoch = 24_000L,
            semanticType = SemanticType.INVEST_TRADE,
            category = Category.INVEST_TRADE,
        )

        try {
            transactionManager.recordGroup(
                group = group,
                entries = listOf(
                    LedgerEntryDraft(INVESTMENT_ACCOUNT_ID, EntryDirection.CREDIT, 1_000L),
                ),
                positionTrade = InvestmentTradeDraft(
                    accountId = INVESTMENT_ACCOUNT_ID,
                    symbol = "BYD",
                    side = TradeSide.BUY,
                    quantityMilli = 1_000L,
                    unitPriceCents = 1_000L,
                    amountCents = 1_000L,
                ),
            )
            fail("现金不足时应抛出 InsufficientBalanceException")
        } catch (_: InsufficientBalanceException) {
            // 预期异常
        }

        assertEquals(500L, database.accountDao().getById(INVESTMENT_ACCOUNT_ID)?.balanceCents)
        assertEquals(0, database.investmentPositionDao().count())
        assertEquals(0, database.investmentTradeDao().count())
        assertEquals(0, database.transferGroupDao().count())
    }

    @Test
    fun recordInvestSell_realizesPnlUsingWeightedAverageCost() = runBlocking {
        insertInvestmentAccount(balanceCents = 10_000L)
        recordBuy(groupId = "tg-buy-1", epoch = 25_000L)
        val sellGroup = groupOf(
            id = "tg-sell-1",
            occurredAtEpoch = 26_000L,
            semanticType = SemanticType.INVEST_TRADE,
            category = Category.INVEST_TRADE,
        )

        // 买入后：现金 9_000，持仓 1_000 股、成本 1_000
        // 卖出 500 股得 1_500；卖出成本 = 1_000 × 500 / 1_000 = 500，已实现盈亏 1_000
        transactionManager.recordGroup(
            group = sellGroup,
            entries = listOf(
                LedgerEntryDraft(INVESTMENT_ACCOUNT_ID, EntryDirection.DEBIT, 1_500L),
            ),
            positionTrade = InvestmentTradeDraft(
                accountId = INVESTMENT_ACCOUNT_ID,
                symbol = "BYD",
                side = TradeSide.SELL,
                quantityMilli = 500L,
                unitPriceCents = 3_000L,
                amountCents = 1_500L,
            ),
        )

        assertEquals(10_500L, database.accountDao().getById(INVESTMENT_ACCOUNT_ID)?.balanceCents)
        val position = database.investmentPositionDao()
            .getByAccountAndSymbol(INVESTMENT_ACCOUNT_ID, "BYD")
        assertEquals(500L, position?.quantityMilli)
        assertEquals(500L, position?.costCents)
        assertEquals(1_000L, position?.realizedPnlCents)
        val sellTrade = database.investmentTradeDao().getByGroupId(sellGroup.id)
        assertEquals(500L, sellTrade?.costBasisCents)
        assertEquals(1_000L, sellTrade?.realizedPnlCents)
    }

    @Test
    fun recordInvestSell_exceedingHolding_rollsBack() = runBlocking {
        insertInvestmentAccount(balanceCents = 10_000L)
        recordBuy(groupId = "tg-buy-2", epoch = 27_000L)
        val sellGroup = groupOf(
            id = "tg-sell-2",
            occurredAtEpoch = 28_000L,
            semanticType = SemanticType.INVEST_TRADE,
            category = Category.INVEST_TRADE,
        )

        try {
            transactionManager.recordGroup(
                group = sellGroup,
                entries = listOf(
                    LedgerEntryDraft(INVESTMENT_ACCOUNT_ID, EntryDirection.DEBIT, 4_500L),
                ),
                positionTrade = InvestmentTradeDraft(
                    accountId = INVESTMENT_ACCOUNT_ID,
                    symbol = "BYD",
                    side = TradeSide.SELL,
                    quantityMilli = 1_500L,
                    unitPriceCents = 3_000L,
                    amountCents = 4_500L,
                ),
            )
            fail("卖出数量超过持仓时应抛出 InsufficientHoldingException")
        } catch (_: InsufficientHoldingException) {
            // 预期异常
        }

        assertEquals(9_000L, database.accountDao().getById(INVESTMENT_ACCOUNT_ID)?.balanceCents)
        assertEquals(1, database.transferGroupDao().count())
        assertEquals(1, database.investmentTradeDao().count())
        val position = database.investmentPositionDao()
            .getByAccountAndSymbol(INVESTMENT_ACCOUNT_ID, "BYD")
        assertEquals(1_000L, position?.quantityMilli)
        assertEquals(1_000L, position?.costCents)
    }

    @Test
    fun deleteInvestSell_restoresCashAndPosition() = runBlocking {
        insertInvestmentAccount(balanceCents = 10_000L)
        recordBuy(groupId = "tg-buy-3", epoch = 29_000L)
        val sellGroup = groupOf(
            id = "tg-sell-3",
            occurredAtEpoch = 30_000L,
            semanticType = SemanticType.INVEST_TRADE,
            category = Category.INVEST_TRADE,
        )
        transactionManager.recordGroup(
            group = sellGroup,
            entries = listOf(
                LedgerEntryDraft(INVESTMENT_ACCOUNT_ID, EntryDirection.DEBIT, 1_500L),
            ),
            positionTrade = InvestmentTradeDraft(
                accountId = INVESTMENT_ACCOUNT_ID,
                symbol = "BYD",
                side = TradeSide.SELL,
                quantityMilli = 500L,
                unitPriceCents = 3_000L,
                amountCents = 1_500L,
            ),
        )

        transactionManager.deleteGroup(sellGroup.id)

        assertEquals(9_000L, database.accountDao().getById(INVESTMENT_ACCOUNT_ID)?.balanceCents)
        val position = database.investmentPositionDao()
            .getByAccountAndSymbol(INVESTMENT_ACCOUNT_ID, "BYD")
        assertEquals(1_000L, position?.quantityMilli)
        assertEquals(1_000L, position?.costCents)
        assertEquals(0L, position?.realizedPnlCents)
        assertEquals(1, database.investmentTradeDao().count())
        assertEquals(1, database.transferGroupDao().count())
    }

    @Test
    fun updateInvestBuy_recomputesCashAndPosition() = runBlocking {
        insertInvestmentAccount(balanceCents = 10_000L)
        recordBuy(groupId = "tg-buy-update", epoch = 31_000L)
        val group = database.transferGroupDao().getById("tg-buy-update")!!
            .let { entity ->
                TransferGroup(
                    id = entity.id,
                    timestampText = entity.timestampText,
                    occurredAtEpoch = entity.occurredAtEpoch,
                    semanticType = entity.semanticType,
                    category = entity.category,
                    subCategoryId = entity.subCategoryId,
                    projectId = entity.projectId,
                    note = entity.note,
                    linkedGroupId = entity.linkedGroupId,
                )
            }

        transactionManager.updateGroup(
            oldGroupId = group.id,
            newGroup = group,
            newEntries = listOf(
                LedgerEntryDraft(INVESTMENT_ACCOUNT_ID, EntryDirection.CREDIT, 2_000L),
            ),
            positionTrade = InvestmentTradeDraft(
                accountId = INVESTMENT_ACCOUNT_ID,
                symbol = "BYD",
                side = TradeSide.BUY,
                quantityMilli = 2_000L,
                unitPriceCents = 1_000L,
                amountCents = 2_000L,
            ),
        )

        assertEquals(8_000L, database.accountDao().getById(INVESTMENT_ACCOUNT_ID)?.balanceCents)
        val position = database.investmentPositionDao()
            .getByAccountAndSymbol(INVESTMENT_ACCOUNT_ID, "BYD")
        assertEquals(2_000L, position?.quantityMilli)
        assertEquals(2_000L, position?.costCents)
        assertEquals(1, database.investmentTradeDao().count())
    }

    @Test
    fun deleteInvestBuy_referencedBySell_isRejected() = runBlocking {
        insertInvestmentAccount(balanceCents = 10_000L)
        recordBuy(groupId = "tg-buy-4", epoch = 32_000L)
        val sellGroup = groupOf(
            id = "tg-sell-4",
            occurredAtEpoch = 33_000L,
            semanticType = SemanticType.INVEST_TRADE,
            category = Category.INVEST_TRADE,
        )
        transactionManager.recordGroup(
            group = sellGroup,
            entries = listOf(
                LedgerEntryDraft(INVESTMENT_ACCOUNT_ID, EntryDirection.DEBIT, 1_500L),
            ),
            positionTrade = InvestmentTradeDraft(
                accountId = INVESTMENT_ACCOUNT_ID,
                symbol = "BYD",
                side = TradeSide.SELL,
                quantityMilli = 500L,
                unitPriceCents = 3_000L,
                amountCents = 1_500L,
            ),
        )

        try {
            transactionManager.deleteGroup("tg-buy-4")
            fail("删除被后续卖出引用的买入记录时应拒绝")
        } catch (_: InsufficientHoldingException) {
            // 预期异常
        }

        assertEquals(10_500L, database.accountDao().getById(INVESTMENT_ACCOUNT_ID)?.balanceCents)
        assertEquals(2, database.transferGroupDao().count())
        assertEquals(2, database.investmentTradeDao().count())
        val position = database.investmentPositionDao()
            .getByAccountAndSymbol(INVESTMENT_ACCOUNT_ID, "BYD")
        assertEquals(500L, position?.quantityMilli)
        assertEquals(500L, position?.costCents)
    }

    private suspend fun recordBuy(groupId: String, epoch: Long) {
        transactionManager.recordGroup(
            group = groupOf(
                id = groupId,
                occurredAtEpoch = epoch,
                semanticType = SemanticType.INVEST_TRADE,
                category = Category.INVEST_TRADE,
            ),
            entries = listOf(
                LedgerEntryDraft(INVESTMENT_ACCOUNT_ID, EntryDirection.CREDIT, 1_000L),
            ),
            positionTrade = InvestmentTradeDraft(
                accountId = INVESTMENT_ACCOUNT_ID,
                symbol = "BYD",
                side = TradeSide.BUY,
                quantityMilli = 1_000L,
                unitPriceCents = 1_000L,
                amountCents = 1_000L,
            ),
        )
    }

    private suspend fun insertSecondDebitAccount(balanceCents: Long) {
        database.accountDao().insert(
            AccountEntity(
                id = SECOND_ACCOUNT_ID,
                type = AccountType.BANK_DEBIT,
                name = "招商银行借记卡",
                balanceCents = balanceCents,
                creditLimitCents = null,
                billingDay = null,
                dueDay = null,
                enabled = true,
                createdAt = 2L,
            ),
        )
    }

    private suspend fun insertInvestmentAccount(balanceCents: Long) {
        database.accountDao().insert(
            AccountEntity(
                id = INVESTMENT_ACCOUNT_ID,
                type = AccountType.INVESTMENT,
                name = "股票账户",
                balanceCents = balanceCents,
                creditLimitCents = null,
                billingDay = null,
                dueDay = null,
                enabled = true,
                createdAt = 3L,
            ),
        )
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
        const val SECOND_ACCOUNT_ID = "acc-cmb"
        const val CREDIT_CARD_ID = "acc-credit"
        const val INVESTMENT_ACCOUNT_ID = "acc-invest"
    }
}
