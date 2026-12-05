package lab.amateur.note.data.transaction

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import lab.amateur.note.data.local.NiceNoteDatabase
import lab.amateur.note.data.local.entity.AccountEntity
import lab.amateur.note.domain.exception.InsufficientBalanceException
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.model.DebtInput
import lab.amateur.note.domain.model.DebtStatus
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.LedgerEntryDraft
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.TransferGroup
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DebtTransactionManagerTest {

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

    @Test
    fun recordLend_deductsAccountAndCreatesOpenDebt() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)

        val group = groupOf(
            id = "tg-lend",
            semanticType = SemanticType.DEBT_LEND,
            category = Category.DEBT_LEND,
            note = "买水果",
        )
        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 10_000L),
            ),
            debtInput = DebtInput("张三", DUE_EPOCH),
        )

        assertEquals(0L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        val debt = database.debtDao().getByIssueGroupId(group.id)!!
        assertEquals(DebtDirection.LEND, debt.direction)
        assertEquals(10_000L, debt.principalCents)
        assertEquals(0L, debt.settledCents)
        assertEquals(DUE_EPOCH, debt.dueDateEpoch)
        assertEquals(DebtStatus.OPEN, debt.status)
        assertEquals("买水果", debt.note)
        val counterparty = database.counterpartyDao().getById(debt.counterpartyId)!!
        assertEquals("张三", counterparty.name)
        assertEquals(1, database.counterpartyDao().count())
    }

    @Test
    fun recordLend_reusesCounterpartyByTrimmedName() = runBlocking {
        insertDebitAccount(balanceCents = 20_000L)

        val first = groupOf(
            id = "tg-lend-1",
            semanticType = SemanticType.DEBT_LEND,
            category = Category.DEBT_LEND,
        )
        transactionManager.recordGroup(
            group = first,
            entries = listOf(LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 5_000L)),
            debtInput = DebtInput("张三", DUE_EPOCH),
        )
        val second = groupOf(
            id = "tg-lend-2",
            semanticType = SemanticType.DEBT_LEND,
            category = Category.DEBT_LEND,
        )
        transactionManager.recordGroup(
            group = second,
            entries = listOf(LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 3_000L)),
            debtInput = DebtInput(" 张三 ", DUE_EPOCH + 1_000L),
        )

        assertEquals(1, database.counterpartyDao().count())
        assertEquals(2, database.debtDao().count())
        val firstDebt = database.debtDao().getByIssueGroupId(first.id)!!
        val secondDebt = database.debtDao().getByIssueGroupId(second.id)!!
        assertEquals(firstDebt.counterpartyId, secondDebt.counterpartyId)
    }

    @Test
    fun recordLend_insufficientBalance_rollsBackDebtAndCounterparty() = runBlocking {
        insertDebitAccount(balanceCents = 1_000L)
        val group = groupOf(
            id = "tg-lend-fail",
            semanticType = SemanticType.DEBT_LEND,
            category = Category.DEBT_LEND,
        )

        try {
            transactionManager.recordGroup(
                group = group,
                entries = listOf(
                    LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 2_000L),
                ),
                debtInput = DebtInput("张三", DUE_EPOCH),
            )
            fail("余额不足时应抛出 InsufficientBalanceException")
        } catch (_: InsufficientBalanceException) {
            // 预期异常
        }

        assertEquals(1_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(0, database.transferGroupDao().count())
        assertEquals(0, database.ledgerEntryDao().count())
        assertEquals(0, database.debtDao().count())
        assertEquals(0, database.counterpartyDao().count())
    }

    @Test
    fun recordLend_withCreditCard_isRejected() = runBlocking {
        insertCreditCard()
        val group = groupOf(
            id = "tg-lend-credit",
            semanticType = SemanticType.DEBT_LEND,
            category = Category.DEBT_LEND,
        )

        try {
            transactionManager.recordGroup(
                group = group,
                entries = listOf(
                    LedgerEntryDraft(CREDIT_CARD_ID, EntryDirection.DEBIT, 1_000L),
                ),
                debtInput = DebtInput("张三", DUE_EPOCH),
            )
            fail("信用卡参与借贷应被拒绝")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertEquals(0, database.transferGroupDao().count())
        assertEquals(0, database.debtDao().count())
    }

    @Test
    fun recordLend_withInvestmentAccount_isRejected() = runBlocking {
        insertInvestmentAccount()
        val group = groupOf(
            id = "tg-lend-invest",
            semanticType = SemanticType.DEBT_LEND,
            category = Category.DEBT_LEND,
        )

        try {
            transactionManager.recordGroup(
                group = group,
                entries = listOf(
                    LedgerEntryDraft(INVESTMENT_ID, EntryDirection.CREDIT, 1_000L),
                ),
                debtInput = DebtInput("张三", DUE_EPOCH),
            )
            fail("投资账户参与借贷应被拒绝")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertEquals(0, database.transferGroupDao().count())
        assertEquals(0, database.debtDao().count())
    }

    @Test
    fun recordBorrow_addsAccountBalanceAndCreatesBorrowDebt() = runBlocking {
        insertCashAccount(balanceCents = 0L)
        val group = groupOf(
            id = "tg-borrow",
            semanticType = SemanticType.DEBT_BORROW,
            category = Category.DEBT_BORROW,
        )

        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(CASH_ID, EntryDirection.DEBIT, 8_000L),
            ),
            debtInput = DebtInput("李四", DUE_EPOCH),
        )

        assertEquals(8_000L, database.accountDao().getById(CASH_ID)?.balanceCents)
        val debt = database.debtDao().getByIssueGroupId(group.id)!!
        assertEquals(DebtDirection.BORROW, debt.direction)
        assertEquals(8_000L, debt.principalCents)
        assertEquals(DebtStatus.OPEN, debt.status)
    }

    @Test
    fun recordReceive_partiallySettlesLendDebt() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)
        val lend = groupOf(
            id = "tg-lend-partial",
            semanticType = SemanticType.DEBT_LEND,
            category = Category.DEBT_LEND,
        )
        transactionManager.recordGroup(
            group = lend,
            entries = listOf(LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 10_000L)),
            debtInput = DebtInput("张三", DUE_EPOCH),
        )
        val receive = groupOf(
            id = "tg-receive-partial",
            semanticType = SemanticType.DEBT_RECEIVE,
            category = Category.DEBT_RECEIVE,
            linkedGroupId = lend.id,
        )

        transactionManager.recordGroup(
            group = receive,
            entries = listOf(LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 4_000L)),
        )

        assertEquals(4_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        val debt = database.debtDao().getByIssueGroupId(lend.id)!!
        assertEquals(4_000L, debt.settledCents)
        assertEquals(6_000L, debt.principalCents - debt.settledCents)
        assertEquals(DebtStatus.OPEN, debt.status)
    }

    @Test
    fun recordReceive_fullAmount_marksDebtSettled() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)
        val lend = lend(amountCents = 10_000L, groupId = "tg-lend-full")
        val receive = groupOf(
            id = "tg-receive-full",
            semanticType = SemanticType.DEBT_RECEIVE,
            category = Category.DEBT_RECEIVE,
            linkedGroupId = lend.id,
        )

        transactionManager.recordGroup(
            group = receive,
            entries = listOf(LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 10_000L)),
        )

        val debt = database.debtDao().getByIssueGroupId(lend.id)!!
        assertEquals(10_000L, debt.settledCents)
        assertEquals(DebtStatus.SETTLED, debt.status)
        assertEquals(10_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
    }

    @Test
    fun recordReceive_exceedingRemaining_isRejected() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)
        val lend = lend(amountCents = 10_000L, groupId = "tg-lend-over")
        receive(lendGroupId = lend.id, groupId = "tg-receive-1", amountCents = 4_000L)
        val over = groupOf(
            id = "tg-receive-over",
            semanticType = SemanticType.DEBT_RECEIVE,
            category = Category.DEBT_RECEIVE,
            linkedGroupId = lend.id,
        )

        try {
            transactionManager.recordGroup(
                group = over,
                entries = listOf(LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 7_000L)),
            )
            fail("超过未结清余额应被拒绝")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertEquals(4_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        val debt = database.debtDao().getByIssueGroupId(lend.id)!!
        assertEquals(4_000L, debt.settledCents)
        assertNull(database.transferGroupDao().getById(over.id))
    }

    @Test
    fun recordReceive_againstBorrowDebt_isRejected() = runBlocking {
        insertCashAccount(balanceCents = 0L)
        val borrow = groupOf(
            id = "tg-borrow-wrong",
            semanticType = SemanticType.DEBT_BORROW,
            category = Category.DEBT_BORROW,
        )
        transactionManager.recordGroup(
            group = borrow,
            entries = listOf(LedgerEntryDraft(CASH_ID, EntryDirection.DEBIT, 5_000L)),
            debtInput = DebtInput("李四", DUE_EPOCH),
        )
        val receive = groupOf(
            id = "tg-receive-wrong",
            semanticType = SemanticType.DEBT_RECEIVE,
            category = Category.DEBT_RECEIVE,
            linkedGroupId = borrow.id,
        )

        try {
            transactionManager.recordGroup(
                group = receive,
                entries = listOf(LedgerEntryDraft(CASH_ID, EntryDirection.DEBIT, 1_000L)),
            )
            fail("收款不能冲减借入债务")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertEquals(5_000L, database.accountDao().getById(CASH_ID)?.balanceCents)
        assertEquals(
            0L,
            database.debtDao().getByIssueGroupId(borrow.id)?.settledCents,
        )
    }

    @Test
    fun recordReceive_onSettledDebt_isRejected() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)
        val lend = lend(amountCents = 10_000L, groupId = "tg-lend-settled")
        receive(lendGroupId = lend.id, groupId = "tg-receive-settle-all", amountCents = 10_000L)
        val another = groupOf(
            id = "tg-receive-after-settled",
            semanticType = SemanticType.DEBT_RECEIVE,
            category = Category.DEBT_RECEIVE,
            linkedGroupId = lend.id,
        )

        try {
            transactionManager.recordGroup(
                group = another,
                entries = listOf(LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 1L)),
            )
            fail("已结清债务不能再收款")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertNull(database.transferGroupDao().getById(another.id))
        assertEquals(
            DebtStatus.SETTLED,
            database.debtDao().getByIssueGroupId(lend.id)?.status,
        )
    }

    @Test
    fun recordRepay_partiallySettlesBorrowDebt() = runBlocking {
        insertDebitAccount(balanceCents = 0L)
        val borrow = groupOf(
            id = "tg-borrow-repay",
            semanticType = SemanticType.DEBT_BORROW,
            category = Category.DEBT_BORROW,
        )
        transactionManager.recordGroup(
            group = borrow,
            entries = listOf(LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 10_000L)),
            debtInput = DebtInput("李四", DUE_EPOCH),
        )
        val repay = groupOf(
            id = "tg-repay",
            semanticType = SemanticType.DEBT_REPAY,
            category = Category.DEBT_REPAY,
            linkedGroupId = borrow.id,
        )

        transactionManager.recordGroup(
            group = repay,
            entries = listOf(LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 4_000L)),
        )

        assertEquals(6_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        val debt = database.debtDao().getByIssueGroupId(borrow.id)!!
        assertEquals(4_000L, debt.settledCents)
        assertEquals(DebtStatus.OPEN, debt.status)
    }

    @Test
    fun updateReceive_adjustsSettledAmount() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)
        val lend = lend(amountCents = 10_000L, groupId = "tg-lend-upd-receive")
        val receive = receive(
            lendGroupId = lend.id,
            groupId = "tg-receive-upd",
            amountCents = 4_000L,
        )

        transactionManager.updateGroup(
            oldGroupId = receive.id,
            newGroup = receive,
            newEntries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 6_000L),
            ),
        )

        assertEquals(6_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        val debt = database.debtDao().getByIssueGroupId(lend.id)!!
        assertEquals(6_000L, debt.settledCents)
        assertEquals(DebtStatus.OPEN, debt.status)
        val entry = database.ledgerEntryDao().getByGroupId(receive.id).single()
        assertEquals(6_000L, entry.amountCents)
    }

    @Test
    fun updateReceive_exceedingRestoredRemaining_rollsBack() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)
        val lend = lend(amountCents = 10_000L, groupId = "tg-lend-upd-over")
        val receive = receive(
            lendGroupId = lend.id,
            groupId = "tg-receive-upd-over",
            amountCents = 4_000L,
        )

        try {
            transactionManager.updateGroup(
                oldGroupId = receive.id,
                newGroup = receive,
                newEntries = listOf(
                    LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 11_000L),
                ),
            )
            fail("修改后的收款金额超过债务未结清余额应被拒绝")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertEquals(4_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        val debt = database.debtDao().getByIssueGroupId(lend.id)!!
        assertEquals(4_000L, debt.settledCents)
        assertEquals(
            4_000L,
            database.ledgerEntryDao().getByGroupId(receive.id).single().amountCents,
        )
    }

    @Test
    fun updateReceive_canSwitchToAnotherOpenDebt() = runBlocking {
        insertDebitAccount(balanceCents = 20_000L)
        val first = lend(amountCents = 10_000L, groupId = "tg-lend-first")
        val second = lend(amountCents = 5_000L, groupId = "tg-lend-second")
        val receive = receive(
            lendGroupId = first.id,
            groupId = "tg-receive-switch",
            amountCents = 4_000L,
        )

        transactionManager.updateGroup(
            oldGroupId = receive.id,
            newGroup = receive.copy(linkedGroupId = second.id),
            newEntries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, 4_000L),
            ),
        )

        val firstDebt = database.debtDao().getByIssueGroupId(first.id)!!
        val secondDebt = database.debtDao().getByIssueGroupId(second.id)!!
        assertEquals(0L, firstDebt.settledCents)
        assertEquals(DebtStatus.OPEN, firstDebt.status)
        assertEquals(4_000L, secondDebt.settledCents)
        assertEquals(
            second.id,
            database.transferGroupDao().getById(receive.id)?.linkedGroupId,
        )
    }

    @Test
    fun deleteReceive_restoresDebtSettlement() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)
        val lend = lend(amountCents = 10_000L, groupId = "tg-lend-del-receive")
        val receive = receive(
            lendGroupId = lend.id,
            groupId = "tg-receive-del",
            amountCents = 4_000L,
        )

        transactionManager.deleteGroup(receive.id)

        assertEquals(0L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        val debt = database.debtDao().getByIssueGroupId(lend.id)!!
        assertEquals(0L, debt.settledCents)
        assertEquals(DebtStatus.OPEN, debt.status)
        assertEquals(1, database.transferGroupDao().count())
    }

    @Test
    fun deleteReceive_afterFullSettlement_reopensDebt() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)
        val lend = lend(amountCents = 10_000L, groupId = "tg-lend-full-del")
        val receive = receive(
            lendGroupId = lend.id,
            groupId = "tg-receive-full-del",
            amountCents = 10_000L,
        )

        transactionManager.deleteGroup(receive.id)

        val debt = database.debtDao().getByIssueGroupId(lend.id)!!
        assertEquals(0L, debt.settledCents)
        assertEquals(DebtStatus.OPEN, debt.status)
    }

    @Test
    fun deleteLend_withSettlements_isRejected() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)
        val lend = lend(amountCents = 10_000L, groupId = "tg-lend-del-blocked")
        receive(lendGroupId = lend.id, groupId = "tg-receive-block", amountCents = 4_000L)

        try {
            transactionManager.deleteGroup(lend.id)
            fail("已有收款的借出记录禁止删除")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        assertNotNull(database.transferGroupDao().getById(lend.id))
        val debt = database.debtDao().getByIssueGroupId(lend.id)!!
        assertEquals(4_000L, debt.settledCents)
        assertEquals(2, database.transferGroupDao().count())
    }

    @Test
    fun updateLend_amountWithSettlements_isRejected() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)
        val lend = lend(amountCents = 10_000L, groupId = "tg-lend-upd-blocked")
        receive(lendGroupId = lend.id, groupId = "tg-receive-upd-block", amountCents = 4_000L)

        try {
            transactionManager.updateGroup(
                oldGroupId = lend.id,
                newGroup = lend,
                newEntries = listOf(
                    LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 8_000L),
                ),
                debtInput = DebtInput("张三", DUE_EPOCH),
            )
            fail("已有收款的借出记录禁止修改借款金额")
        } catch (_: IllegalArgumentException) {
            // 预期异常
        }

        val debt = database.debtDao().getByIssueGroupId(lend.id)!!
        assertEquals(10_000L, debt.principalCents)
        assertEquals(4_000L, debt.settledCents)
        assertEquals(10_000L, database.ledgerEntryDao().getByGroupId(lend.id).single().amountCents)
    }

    @Test
    fun updateLend_withSettlement_allowsChangingCounterpartyAndDueDate() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)
        val lend = lend(amountCents = 10_000L, groupId = "tg-lend-upd-meta")
        receive(lendGroupId = lend.id, groupId = "tg-receive-upd-meta", amountCents = 4_000L)

        transactionManager.updateGroup(
            oldGroupId = lend.id,
            newGroup = lend,
            newEntries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 10_000L),
            ),
            debtInput = DebtInput("李四", DUE_EPOCH + 86_400_000L),
        )

        val debt = database.debtDao().getByIssueGroupId(lend.id)!!
        val counterparty = database.counterpartyDao().getById(debt.counterpartyId)!!
        assertEquals("李四", counterparty.name)
        assertEquals(DUE_EPOCH + 86_400_000L, debt.dueDateEpoch)
        assertEquals(10_000L, debt.principalCents)
        assertEquals(4_000L, debt.settledCents)
        assertEquals(DebtStatus.OPEN, debt.status)
    }

    @Test
    fun deleteLend_withoutSettlement_removesDebtAndRestoresBalance() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)
        val lend = lend(amountCents = 10_000L, groupId = "tg-lend-del-plain")

        transactionManager.deleteGroup(lend.id)

        assertEquals(10_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(0, database.debtDao().count())
        assertEquals(0, database.transferGroupDao().count())
    }

    @Test
    fun updateLend_withoutSettlement_updatesDebtMetadataAndPrincipal() = runBlocking {
        insertDebitAccount(balanceCents = 10_000L)
        val lend = lend(
            amountCents = 10_000L,
            groupId = "tg-lend-upd-plain",
            counterpartyName = "张三",
            dueDateEpoch = DUE_EPOCH,
        )

        transactionManager.updateGroup(
            oldGroupId = lend.id,
            newGroup = lend,
            newEntries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, 8_000L),
            ),
            debtInput = DebtInput("李四", DUE_EPOCH + 86_400_000L),
        )

        assertEquals(2_000L, database.accountDao().getById(ACCOUNT_ID)?.balanceCents)
        assertEquals(1, database.debtDao().count())
        val debt = database.debtDao().getByIssueGroupId(lend.id)!!
        assertEquals(8_000L, debt.principalCents)
        assertEquals(0L, debt.settledCents)
        assertEquals(DUE_EPOCH + 86_400_000L, debt.dueDateEpoch)
        val counterparty = database.counterpartyDao().getById(debt.counterpartyId)!!
        assertEquals("李四", counterparty.name)
    }

    private suspend fun lend(
        amountCents: Long,
        groupId: String,
        counterpartyName: String = "张三",
        dueDateEpoch: Long = DUE_EPOCH,
    ): TransferGroup {
        val group = groupOf(
            id = groupId,
            semanticType = SemanticType.DEBT_LEND,
            category = Category.DEBT_LEND,
        )
        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.CREDIT, amountCents),
            ),
            debtInput = DebtInput(counterpartyName, dueDateEpoch),
        )
        return group
    }

    private suspend fun receive(
        lendGroupId: String,
        groupId: String,
        amountCents: Long,
    ): TransferGroup {
        val group = groupOf(
            id = groupId,
            semanticType = SemanticType.DEBT_RECEIVE,
            category = Category.DEBT_RECEIVE,
            linkedGroupId = lendGroupId,
        )
        transactionManager.recordGroup(
            group = group,
            entries = listOf(
                LedgerEntryDraft(ACCOUNT_ID, EntryDirection.DEBIT, amountCents),
            ),
        )
        return group
    }

    private suspend fun insertDebitAccount(balanceCents: Long) {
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

    private suspend fun insertCashAccount(balanceCents: Long) {
        database.accountDao().insert(
            AccountEntity(
                id = CASH_ID,
                type = AccountType.CASH,
                name = "现金",
                balanceCents = balanceCents,
                creditLimitCents = null,
                billingDay = null,
                dueDay = null,
                enabled = true,
                createdAt = 1L,
            ),
        )
    }

    private suspend fun insertCreditCard() {
        database.accountDao().insert(
            AccountEntity(
                id = CREDIT_CARD_ID,
                type = AccountType.CREDIT,
                name = "银行信用卡",
                balanceCents = 0L,
                creditLimitCents = 500_000L,
                billingDay = 5,
                dueDay = 20,
                enabled = true,
                createdAt = 2L,
            ),
        )
    }

    private suspend fun insertInvestmentAccount() {
        database.accountDao().insert(
            AccountEntity(
                id = INVESTMENT_ID,
                type = AccountType.INVESTMENT,
                name = "股票账户",
                balanceCents = 10_000L,
                creditLimitCents = null,
                billingDay = null,
                dueDay = null,
                enabled = true,
                createdAt = 3L,
            ),
        )
    }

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
        const val DUE_EPOCH = 1_800_000_000_000L
    }
}
