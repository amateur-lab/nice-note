package lab.amateur.note.data.transaction

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import lab.amateur.note.data.local.NiceNoteDatabase
import lab.amateur.note.data.local.entity.AccountEntity
import lab.amateur.note.domain.exception.InsufficientBalanceException
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.AdjustmentInput
import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.LedgerEntryDraft
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.TransferGroup
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 切片 12：退款/报销与余额调整的事务测试。
 * 覆盖借记卡/现金/信用卡退款、投资账户拒绝、余额调整的四个方向、额度上限、
 * 修改时基于回滚后的余额重算差额，以及删除逆操作。
 */
@RunWith(AndroidJUnit4::class)
class RefundAdjustmentTransactionManagerTest {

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
            counterpartyDao = database.counterpartyDao(),
            debtDao = database.debtDao(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    // ---------- 退款/报销 ----------

    @Test
    fun recordRefund_intoDebitAccount_increasesBalanceAndLinksExpense() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        val group = groupOf(
            id = "tg-refund-bank",
            semanticType = SemanticType.REFUND,
            category = Category.REFUND,
            linkedGroupId = "tg-expense",
        )

        transactionManager.recordGroup(
            group = group,
            entries = listOf(LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 3_000L)),
        )

        assertEquals(13_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals(3_000L, entry.amountCents)
        assertEquals(13_000L, entry.balanceAfterCents)
        assertEquals("tg-expense", database.transferGroupDao().getById(group.id)?.linkedGroupId)
    }

    @Test
    fun recordRefund_intoCashAccount_increasesBalance() = runBlocking {
        insertAccount(CASH_ID, AccountType.CASH, balanceCents = 100L)
        val group = groupOf(
            id = "tg-refund-cash",
            semanticType = SemanticType.REFUND,
            category = Category.REFUND,
        )

        transactionManager.recordGroup(
            group = group,
            entries = listOf(LedgerEntryDraft(CASH_ID, EntryDirection.DEBIT, 900L)),
        )

        assertEquals(1_000L, database.accountDao().getById(CASH_ID)?.balanceCents)
    }

    @Test
    fun recordRefund_intoCreditCard_reducesDebt() = runBlocking {
        insertAccount(
            CREDIT_CARD_ID,
            AccountType.CREDIT,
            balanceCents = 5_000L,
            creditLimitCents = 100_000L,
        )
        val group = groupOf(
            id = "tg-refund-credit",
            semanticType = SemanticType.REFUND,
            category = Category.REFUND,
        )

        transactionManager.recordGroup(
            group = group,
            entries = listOf(LedgerEntryDraft(CREDIT_CARD_ID, EntryDirection.DEBIT, 2_000L)),
        )

        assertEquals(3_000L, database.accountDao().getById(CREDIT_CARD_ID)?.balanceCents)
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals(3_000L, entry.balanceAfterCents)
    }

    @Test
    fun recordRefund_exceedingCreditDebt_isRejected() = runBlocking {
        insertAccount(
            CREDIT_CARD_ID,
            AccountType.CREDIT,
            balanceCents = 1_000L,
            creditLimitCents = 100_000L,
        )
        val group = groupOf(
            id = "tg-refund-credit-over",
            semanticType = SemanticType.REFUND,
            category = Category.REFUND,
        )

        try {
            transactionManager.recordGroup(
                group = group,
                entries = listOf(
                    LedgerEntryDraft(CREDIT_CARD_ID, EntryDirection.DEBIT, 2_000L),
                ),
            )
            fail("退款金额超过信用卡当前欠款应被拒绝")
        } catch (_: InsufficientBalanceException) {
            // 预期异常
        }

        assertEquals(1_000L, database.accountDao().getById(CREDIT_CARD_ID)?.balanceCents)
        assertNull(database.transferGroupDao().getById(group.id))
        assertEquals(0, database.ledgerEntryDao().count())
    }

    @Test
    fun recordRefund_intoInvestmentAccount_isRejected() = runBlocking {
        insertAccount(INVESTMENT_ID, AccountType.INVESTMENT, balanceCents = 10_000L)
        val group = groupOf(
            id = "tg-refund-invest",
            semanticType = SemanticType.REFUND,
            category = Category.REFUND,
        )

        try {
            transactionManager.recordGroup(
                group = group,
                entries = listOf(
                    LedgerEntryDraft(INVESTMENT_ID, EntryDirection.DEBIT, 1_000L),
                ),
            )
            fail("投资账户不能作为退款入账账户")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertEquals(10_000L, database.accountDao().getById(INVESTMENT_ID)?.balanceCents)
        assertNull(database.transferGroupDao().getById(group.id))
    }

    @Test
    fun updateRefund_reversesOldEntryAndAppliesNewAccount() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        insertAccount(
            CREDIT_CARD_ID,
            AccountType.CREDIT,
            balanceCents = 5_000L,
            creditLimitCents = 100_000L,
        )
        val group = groupOf(
            id = "tg-refund-update",
            semanticType = SemanticType.REFUND,
            category = Category.REFUND,
            linkedGroupId = "tg-expense-1",
        )
        transactionManager.recordGroup(
            group = group,
            entries = listOf(LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 3_000L)),
        )

        transactionManager.updateGroup(
            oldGroupId = group.id,
            newGroup = group.copy(linkedGroupId = "tg-expense-2"),
            newEntries = listOf(
                LedgerEntryDraft(CREDIT_CARD_ID, EntryDirection.DEBIT, 2_000L),
            ),
        )

        assertEquals(10_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(3_000L, database.accountDao().getById(CREDIT_CARD_ID)?.balanceCents)
        assertEquals(1, database.transferGroupDao().count())
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(CREDIT_CARD_ID, entry.accountId)
        assertEquals(2_000L, entry.amountCents)
        assertEquals(3_000L, entry.balanceAfterCents)
        assertEquals("tg-expense-2", database.transferGroupDao().getById(group.id)?.linkedGroupId)
    }

    @Test
    fun deleteRefund_reversesBalance() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        val group = groupOf(
            id = "tg-refund-delete",
            semanticType = SemanticType.REFUND,
            category = Category.REFUND,
        )
        transactionManager.recordGroup(
            group = group,
            entries = listOf(LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 3_000L)),
        )

        transactionManager.deleteGroup(group.id)

        assertEquals(10_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(0, database.transferGroupDao().count())
        assertEquals(0, database.ledgerEntryDao().count())
    }

    // ---------- 余额调整：资产账户 ----------

    @Test
    fun recordAdjustment_assetIncrease_writesDebit() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        val group = adjustmentGroup("tg-adj-up")

        transactionManager.recordGroup(
            group = group,
            entries = emptyList(),
            adjustmentInput = AdjustmentInput(ACCOUNT_ID, 16_000L),
        )

        assertEquals(16_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals(6_000L, entry.amountCents)
        assertEquals(16_000L, entry.balanceAfterCents)
    }

    @Test
    fun recordAdjustment_assetDecrease_writesCredit() = runBlocking {
        insertAccount(CASH_ID, AccountType.CASH, balanceCents = 10_000L)
        val group = adjustmentGroup("tg-adj-down")

        transactionManager.recordGroup(
            group = group,
            entries = emptyList(),
            adjustmentInput = AdjustmentInput(CASH_ID, 4_000L),
        )

        assertEquals(4_000L, database.accountDao().getById(CASH_ID)?.balanceCents)
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(EntryDirection.CREDIT, entry.direction)
        assertEquals(6_000L, entry.amountCents)
        assertEquals(4_000L, entry.balanceAfterCents)
    }

    @Test
    fun recordAdjustment_toZero_writesCreditForFullBalance() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        val group = adjustmentGroup("tg-adj-zero")

        transactionManager.recordGroup(
            group = group,
            entries = emptyList(),
            adjustmentInput = AdjustmentInput(ACCOUNT_ID, 0L),
        )

        assertEquals(0L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(EntryDirection.CREDIT, entry.direction)
        assertEquals(10_000L, entry.amountCents)
    }

    @Test
    fun recordAdjustment_sameAsCurrent_isRejected() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        val group = adjustmentGroup("tg-adj-same")

        try {
            transactionManager.recordGroup(
                group = group,
                entries = emptyList(),
                adjustmentInput = AdjustmentInput(ACCOUNT_ID, 10_000L),
            )
            fail("目标余额与当前余额相同应被拒绝")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertEquals(10_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(0, database.transferGroupDao().count())
    }

    @Test
    fun recordAdjustment_negativeTarget_isRejected() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        val group = adjustmentGroup("tg-adj-negative")

        try {
            transactionManager.recordGroup(
                group = group,
                entries = emptyList(),
                adjustmentInput = AdjustmentInput(ACCOUNT_ID, -1L),
            )
            fail("目标余额为负应被拒绝")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertEquals(10_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(0, database.transferGroupDao().count())
    }

    @Test
    fun recordAdjustment_investmentAccount_adjustsCash() = runBlocking {
        insertAccount(INVESTMENT_ID, AccountType.INVESTMENT, balanceCents = 10_000L)
        val group = adjustmentGroup("tg-adj-invest")

        transactionManager.recordGroup(
            group = group,
            entries = emptyList(),
            adjustmentInput = AdjustmentInput(INVESTMENT_ID, 8_000L),
        )

        assertEquals(8_000L, database.accountDao().getById(INVESTMENT_ID)?.balanceCents)
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(EntryDirection.CREDIT, entry.direction)
        assertEquals(2_000L, entry.amountCents)
    }

    // ---------- 余额调整：信用卡按欠款换算 ----------

    @Test
    fun recordAdjustment_creditCardDebtIncrease_writesCredit() = runBlocking {
        insertAccount(
            CREDIT_CARD_ID,
            AccountType.CREDIT,
            balanceCents = 10_000L,
            creditLimitCents = 500_000L,
        )
        val group = adjustmentGroup("tg-adj-credit-up")

        transactionManager.recordGroup(
            group = group,
            entries = emptyList(),
            adjustmentInput = AdjustmentInput(CREDIT_CARD_ID, 30_000L),
        )

        assertEquals(30_000L, database.accountDao().getById(CREDIT_CARD_ID)?.balanceCents)
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        // 欠款增加是负债增加，方向为 CREDIT。
        assertEquals(EntryDirection.CREDIT, entry.direction)
        assertEquals(20_000L, entry.amountCents)
        assertEquals(30_000L, entry.balanceAfterCents)
    }

    @Test
    fun recordAdjustment_creditCardDebtDecrease_writesDebit() = runBlocking {
        insertAccount(
            CREDIT_CARD_ID,
            AccountType.CREDIT,
            balanceCents = 10_000L,
            creditLimitCents = 500_000L,
        )
        val group = adjustmentGroup("tg-adj-credit-down")

        transactionManager.recordGroup(
            group = group,
            entries = emptyList(),
            adjustmentInput = AdjustmentInput(CREDIT_CARD_ID, 4_000L),
        )

        assertEquals(4_000L, database.accountDao().getById(CREDIT_CARD_ID)?.balanceCents)
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        // 欠款减少是负债减少，方向为 DEBIT。
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals(6_000L, entry.amountCents)
        assertEquals(4_000L, entry.balanceAfterCents)
    }

    @Test
    fun recordAdjustment_creditCardExceedingLimit_isRejected() = runBlocking {
        insertAccount(
            CREDIT_CARD_ID,
            AccountType.CREDIT,
            balanceCents = 10_000L,
            creditLimitCents = 50_000L,
        )
        val group = adjustmentGroup("tg-adj-credit-over")

        try {
            transactionManager.recordGroup(
                group = group,
                entries = emptyList(),
                adjustmentInput = AdjustmentInput(CREDIT_CARD_ID, 60_000L),
            )
            fail("调整后的欠款超过额度应被拒绝")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertEquals(10_000L, database.accountDao().getById(CREDIT_CARD_ID)?.balanceCents)
        assertEquals(0, database.transferGroupDao().count())
    }

    // ---------- 余额调整：修改与删除 ----------

    @Test
    fun updateAdjustment_recomputesFromRestoredBalance() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        val group = adjustmentGroup("tg-adj-update")
        transactionManager.recordGroup(
            group = group,
            entries = emptyList(),
            adjustmentInput = AdjustmentInput(ACCOUNT_ID, 12_000L),
        )

        // 回滚旧的 +2000 后余额为 10000，再向目标 15000 调整，应生成 +5000 分录。
        transactionManager.updateGroup(
            oldGroupId = group.id,
            newGroup = group,
            newEntries = emptyList(),
            adjustmentInput = AdjustmentInput(ACCOUNT_ID, 15_000L),
        )

        assertEquals(15_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(1, database.transferGroupDao().count())
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals(5_000L, entry.amountCents)
        assertEquals(15_000L, entry.balanceAfterCents)
    }

    @Test
    fun updateAdjustment_withLaterTransaction_preservesItsNetEffect() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 8_000L)
        val group = adjustmentGroup("tg-adj-later")
        transactionManager.recordGroup(
            group = group,
            entries = emptyList(),
            adjustmentInput = AdjustmentInput(ACCOUNT_ID, 10_000L),
        )
        val income = groupOf(
            id = "tg-income-after-adjustment",
            semanticType = SemanticType.INCOME,
            category = Category.INCOME,
        )
        transactionManager.recordGroup(
            group = income,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 5_000L),
            ),
        )
        assertEquals(15_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)

        // 只改备注、不改目标：后续收入 5_000 必须保留。
        transactionManager.updateGroup(
            oldGroupId = group.id,
            newGroup = group.copy(note = "只改备注"),
            newEntries = emptyList(),
            adjustmentInput = AdjustmentInput(ACCOUNT_ID, 10_000L),
        )
        assertEquals(15_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(
            10_000L,
            database.ledgerEntryDao().getByGroupId(group.id).single().balanceAfterCents,
        )

        // 目标改为 12_000：只应增加 2_000，当前余额变为 17_000。
        transactionManager.updateGroup(
            oldGroupId = group.id,
            newGroup = group.copy(note = "调整目标"),
            newEntries = emptyList(),
            adjustmentInput = AdjustmentInput(ACCOUNT_ID, 12_000L),
        )
        assertEquals(17_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals(4_000L, entry.amountCents)
        assertEquals(12_000L, entry.balanceAfterCents)
    }

    @Test
    fun updateCreditCardAdjustment_withLaterRepayment_preservesItsNetEffect() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 100_000L)
        insertAccount(
            CREDIT_CARD_ID,
            AccountType.CREDIT,
            balanceCents = 10_000L,
            creditLimitCents = 500_000L,
        )
        val group = adjustmentGroup("tg-adj-credit-later")
        transactionManager.recordGroup(
            group = group,
            entries = emptyList(),
            adjustmentInput = AdjustmentInput(CREDIT_CARD_ID, 20_000L),
        )
        val repay = groupOf(
            id = "tg-repay-after-adjustment",
            semanticType = SemanticType.CREDIT_CARD_REPAY,
            category = Category.CREDIT_CARD_REPAY,
        )
        transactionManager.recordGroup(
            group = repay,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 5_000L),
                LedgerEntryDraft(CREDIT_CARD_ID, EntryDirection.DEBIT, 5_000L),
            ),
        )
        assertEquals(15_000L, database.accountDao().getById(CREDIT_CARD_ID)?.balanceCents)

        // 原目标 20_000、调整前欠款 10_000；后续还款 5_000。
        // 目标改为 22_000 后，当前欠款应为 22_000 - 5_000 = 17_000。
        transactionManager.updateGroup(
            oldGroupId = group.id,
            newGroup = group.copy(note = "调整信用卡目标"),
            newEntries = emptyList(),
            adjustmentInput = AdjustmentInput(CREDIT_CARD_ID, 22_000L),
        )

        assertEquals(17_000L, database.accountDao().getById(CREDIT_CARD_ID)?.balanceCents)
        assertEquals(95_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(EntryDirection.CREDIT, entry.direction)
        assertEquals(12_000L, entry.amountCents)
        assertEquals(22_000L, entry.balanceAfterCents)
    }

    @Test
    fun updateAdjustment_toAnotherAccount_usesNewAccountAsBaseline() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        insertAccount(CASH_ID, AccountType.CASH, balanceCents = 2_000L)
        val group = adjustmentGroup("tg-adj-switch-account")
        transactionManager.recordGroup(
            group = group,
            entries = emptyList(),
            adjustmentInput = AdjustmentInput(ACCOUNT_ID, 12_000L),
        )
        val income = groupOf(
            id = "tg-income-before-account-switch",
            semanticType = SemanticType.INCOME,
            category = Category.INCOME,
        )
        transactionManager.recordGroup(
            group = income,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 3_000L),
            ),
        )
        assertEquals(15_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)

        transactionManager.updateGroup(
            oldGroupId = group.id,
            newGroup = group,
            newEntries = emptyList(),
            adjustmentInput = AdjustmentInput(CASH_ID, 5_000L),
        )

        // 原账户回滚调整、保留后续收入；新账户按自身当前余额调到目标。
        assertEquals(13_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(5_000L, database.accountDao().getById(CASH_ID)?.balanceCents)
        val entry = database.ledgerEntryDao().getByGroupId(group.id).single()
        assertEquals(CASH_ID, entry.accountId)
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals(3_000L, entry.amountCents)
        assertEquals(5_000L, entry.balanceAfterCents)
    }

    @Test
    fun updateExpenseToAdjustment_usesRestoredBalance() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        val expenseGroup = groupOf(
            id = "tg-expense-to-adjust",
            semanticType = SemanticType.EXPENSE,
            category = Category.EXPENSE,
        )
        transactionManager.recordGroup(
            group = expenseGroup,
            entries = listOf(LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 2_000L)),
        )
        assertEquals(8_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)

        transactionManager.updateGroup(
            oldGroupId = expenseGroup.id,
            newGroup = expenseGroup.copy(
                semanticType = SemanticType.ADJUSTMENT,
                category = Category.ADJUSTMENT,
            ),
            newEntries = emptyList(),
            adjustmentInput = AdjustmentInput(ACCOUNT_ID, 7_000L),
        )

        // 旧支出回滚后余额 10000，再调到 7000，生成 -3000 的 CREDIT。
        assertEquals(7_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        val entry = database.ledgerEntryDao().getByGroupId(expenseGroup.id).single()
        assertEquals(EntryDirection.CREDIT, entry.direction)
        assertEquals(3_000L, entry.amountCents)
        assertEquals(7_000L, entry.balanceAfterCents)
    }

    @Test
    fun deleteAdjustment_restoresPreviousBalance() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        val group = adjustmentGroup("tg-adj-delete")
        transactionManager.recordGroup(
            group = group,
            entries = emptyList(),
            adjustmentInput = AdjustmentInput(ACCOUNT_ID, 12_000L),
        )

        transactionManager.deleteGroup(group.id)

        assertEquals(10_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(0, database.transferGroupDao().count())
    }

    // ---------- 余额调整：输入约束 ----------

    @Test
    fun recordAdjustment_withLinkedGroup_isRejected() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        val group = adjustmentGroup("tg-adj-linked", linkedGroupId = "tg-other")

        try {
            transactionManager.recordGroup(
                group = group,
                entries = emptyList(),
                adjustmentInput = AdjustmentInput(ACCOUNT_ID, 12_000L),
            )
            fail("余额调整不能关联其他交易组")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertEquals(0, database.transferGroupDao().count())
    }

    @Test
    fun recordAdjustment_withCallerEntries_isRejected() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        val group = adjustmentGroup("tg-adj-entries")

        try {
            transactionManager.recordGroup(
                group = group,
                entries = listOf(
                    LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 1_000L),
                ),
                adjustmentInput = AdjustmentInput(ACCOUNT_ID, 12_000L),
            )
            fail("余额调整的分录必须由系统生成")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertEquals(10_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(0, database.transferGroupDao().count())
    }

    @Test
    fun recordAdjustment_withoutTarget_isRejected() = runBlocking {
        insertAccount(ACCOUNT_ID, AccountType.BANK_DEBIT, balanceCents = 10_000L)
        val group = adjustmentGroup("tg-adj-no-target")

        try {
            transactionManager.recordGroup(
                group = group,
                entries = emptyList(),
                adjustmentInput = null,
            )
            fail("余额调整缺少目标余额应被拒绝")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertEquals(0, database.transferGroupDao().count())
    }

    private suspend fun insertAccount(
        id: String,
        type: AccountType,
        balanceCents: Long,
        creditLimitCents: Long? = null,
    ) {
        database.accountDao().insert(
            AccountEntity(
                id = id,
                type = type,
                name = "账户-$id",
                balanceCents = balanceCents,
                creditLimitCents = creditLimitCents,
                billingDay = if (type == AccountType.CREDIT) 5 else null,
                dueDay = if (type == AccountType.CREDIT) 20 else null,
                enabled = true,
                createdAt = 0L,
            ),
        )
    }

    private fun adjustmentGroup(
        id: String,
        linkedGroupId: String? = null,
    ): TransferGroup = groupOf(
        id = id,
        semanticType = SemanticType.ADJUSTMENT,
        category = Category.ADJUSTMENT,
        linkedGroupId = linkedGroupId,
    )

    private fun groupOf(
        id: String,
        semanticType: SemanticType,
        category: Category,
        linkedGroupId: String? = null,
        note: String = "",
    ) = TransferGroup(
        id = id,
        timestampText = "2026-12-05-10-30-00-01",
        occurredAtEpoch = 1_000L,
        semanticType = semanticType,
        category = category,
        subCategoryId = null,
        projectId = null,
        note = note,
        linkedGroupId = linkedGroupId,
    )

    private companion object {
        const val ACCOUNT_ID = "acc-icbc"
        const val CASH_ID = "acc-cash"
        const val CREDIT_CARD_ID = "acc-credit"
        const val INVESTMENT_ID = "acc-invest"
    }
}
