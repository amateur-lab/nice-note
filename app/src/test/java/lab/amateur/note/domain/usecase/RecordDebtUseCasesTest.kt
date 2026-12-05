package lab.amateur.note.domain.usecase

import androidx.paging.PagingSource
import lab.amateur.note.domain.model.AdjustmentInput
import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.DebtInput
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.LedgerEntryDraft
import lab.amateur.note.domain.model.RecentExpense
import lab.amateur.note.domain.model.RecentRecord
import lab.amateur.note.domain.model.RecordDetail
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.TransferGroup
import lab.amateur.note.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecordDebtUseCasesTest {

    @Test
    fun recordLend_writesCreditEntryAndDebtInput() = runBlocking {
        val repository = RecordingTransactionRepository()

        RecordDebtLendUseCase(repository)(
            accountId = "bank",
            counterpartyName = " 张三 ",
            dueDateEpoch = 100_000L,
            amountCents = 10_000L,
            note = "买水果",
            occurredAtEpoch = 1_000L,
        )

        val group = repository.recordedGroup!!
        assertEquals(SemanticType.DEBT_LEND, group.semanticType)
        assertEquals(Category.DEBT_LEND, group.category)
        assertNull(group.linkedGroupId)
        assertEquals("买水果", group.note)
        val entry = repository.recordedEntries.single()
        assertEquals("bank", entry.accountId)
        assertEquals(EntryDirection.CREDIT, entry.direction)
        assertEquals(10_000L, entry.amountCents)
        assertEquals(DebtInput("张三", 100_000L), repository.recordedDebtInput)
    }

    @Test
    fun recordBorrow_writesDebitEntryAndDebtInput() = runBlocking {
        val repository = RecordingTransactionRepository()

        RecordDebtBorrowUseCase(repository)(
            accountId = "cash",
            counterpartyName = "李四",
            dueDateEpoch = 200_000L,
            amountCents = 5_000L,
            note = "",
            occurredAtEpoch = 2_000L,
        )

        val group = repository.recordedGroup!!
        assertEquals(SemanticType.DEBT_BORROW, group.semanticType)
        assertEquals(Category.DEBT_BORROW, group.category)
        val entry = repository.recordedEntries.single()
        assertEquals("cash", entry.accountId)
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals(DebtInput("李四", 200_000L), repository.recordedDebtInput)
    }

    @Test
    fun recordReceive_linksDebtIssueGroupAndDebitsAccount() = runBlocking {
        val repository = RecordingTransactionRepository()

        RecordDebtReceiveUseCase(repository)(
            accountId = "bank",
            debtIssueGroupId = "lend-group",
            amountCents = 4_000L,
            note = "收回一部分",
            occurredAtEpoch = 3_000L,
        )

        val group = repository.recordedGroup!!
        assertEquals(SemanticType.DEBT_RECEIVE, group.semanticType)
        assertEquals(Category.DEBT_RECEIVE, group.category)
        assertEquals("lend-group", group.linkedGroupId)
        val entry = repository.recordedEntries.single()
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertNull(repository.recordedDebtInput)
    }

    @Test
    fun recordRepay_linksDebtIssueGroupAndCreditsAccount() = runBlocking {
        val repository = RecordingTransactionRepository()

        RecordDebtRepayUseCase(repository)(
            accountId = "cash",
            debtIssueGroupId = "borrow-group",
            amountCents = 4_000L,
            note = "",
            occurredAtEpoch = 4_000L,
        )

        val group = repository.recordedGroup!!
        assertEquals(SemanticType.DEBT_REPAY, group.semanticType)
        assertEquals(Category.DEBT_REPAY, group.category)
        assertEquals("borrow-group", group.linkedGroupId)
        val entry = repository.recordedEntries.single()
        assertEquals(EntryDirection.CREDIT, entry.direction)
        assertNull(repository.recordedDebtInput)
    }

    @Test(expected = IllegalArgumentException::class)
    fun recordLend_blankCounterparty_isRejected() = runBlocking {
        RecordDebtLendUseCase(RecordingTransactionRepository())(
            accountId = "bank",
            counterpartyName = "   ",
            dueDateEpoch = 100_000L,
            amountCents = 1_000L,
            note = "",
            occurredAtEpoch = 5_000L,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun recordReceive_blankDebtLink_isRejected() = runBlocking {
        RecordDebtReceiveUseCase(RecordingTransactionRepository())(
            accountId = "bank",
            debtIssueGroupId = " ",
            amountCents = 1_000L,
            note = "",
            occurredAtEpoch = 6_000L,
        )
    }

    @Test
    fun updateLend_passesDebtInputAndSingleCreditEntry() = runBlocking {
        val repository = RecordingTransactionRepository()

        UpdateRecordUseCase(repository)(
            groupId = "lend-group",
            occurredAtEpoch = 7_000L,
            semanticType = SemanticType.DEBT_LEND,
            accountId = "bank",
            targetAccountId = null,
            amountCents = 8_000L,
            subCategoryId = null,
            projectId = null,
            linkedGroupId = null,
            note = "",
            counterpartyName = "王五",
            dueDateEpoch = 300_000L,
        )

        val entry = repository.updatedEntries.single()
        assertEquals(EntryDirection.CREDIT, entry.direction)
        assertEquals(8_000L, entry.amountCents)
        assertEquals(DebtInput("王五", 300_000L), repository.updatedDebtInput)
        assertNull(repository.updatedGroup!!.linkedGroupId)
    }

    @Test
    fun updateReceive_usesSelectedDebtIssueGroup() = runBlocking {
        val repository = RecordingTransactionRepository()

        UpdateRecordUseCase(repository)(
            groupId = "receive-group",
            occurredAtEpoch = 8_000L,
            semanticType = SemanticType.DEBT_RECEIVE,
            accountId = "bank",
            targetAccountId = null,
            amountCents = 2_000L,
            subCategoryId = null,
            projectId = null,
            linkedGroupId = "another-lend-group",
            note = "",
        )

        val entry = repository.updatedEntries.single()
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals("another-lend-group", repository.updatedGroup!!.linkedGroupId)
        assertNull(repository.updatedDebtInput)
    }

    private class RecordingTransactionRepository : TransactionRepository {
        var recordedGroup: TransferGroup? = null
        var recordedEntries: List<LedgerEntryDraft> = emptyList()
        var recordedDebtInput: DebtInput? = null
        var updatedGroup: TransferGroup? = null
        var updatedEntries: List<LedgerEntryDraft> = emptyList()
        var updatedDebtInput: DebtInput? = null

        override suspend fun recordGroup(
            group: TransferGroup,
            entries: List<LedgerEntryDraft>,
            debtInput: DebtInput?,
            adjustmentInput: AdjustmentInput?,
        ) {
            recordedGroup = group
            recordedEntries = entries
            recordedDebtInput = debtInput
        }

        override suspend fun updateGroup(
            oldGroupId: String,
            newGroup: TransferGroup,
            entries: List<LedgerEntryDraft>,
            debtInput: DebtInput?,
            adjustmentInput: AdjustmentInput?,
        ) {
            updatedGroup = newGroup
            updatedEntries = entries
            updatedDebtInput = debtInput
        }

        override suspend fun deleteGroup(groupId: String) = Unit

        override suspend fun getRecordDetail(groupId: String): RecordDetail? = null

        override fun recentRecordsPagingSource(): PagingSource<Int, RecentRecord> =
            emptyRecentRecordsPagingSource()

        override fun observeRecentExpenses(limit: Int): Flow<List<RecentExpense>> =
            flowOf(emptyList<RecentExpense>())
    }
}
