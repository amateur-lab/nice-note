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
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordRefundAdjustmentUseCasesTest {

    @Test
    fun recordRefund_writesDebitEntryAndLinkedExpense() = runBlocking {
        val repository = RecordingTransactionRepository()

        RecordRefundUseCase(repository)(
            accountId = "bank",
            amountCents = 3_000L,
            note = " 退运费 ",
            occurredAtEpoch = 1_000L,
            linkedExpenseGroupId = " expense-group ",
        )

        val group = repository.recordedGroup!!
        assertEquals(SemanticType.REFUND, group.semanticType)
        assertEquals(Category.REFUND, group.category)
        assertEquals("expense-group", group.linkedGroupId)
        assertEquals("退运费", group.note)
        val entry = repository.recordedEntries.single()
        assertEquals("bank", entry.accountId)
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals(3_000L, entry.amountCents)
        assertNull(repository.recordedDebtInput)
        assertNull(repository.recordedAdjustmentInput)
    }

    @Test
    fun recordRefund_blankLinkedExpense_isStoredAsNull() = runBlocking {
        val repository = RecordingTransactionRepository()

        RecordRefundUseCase(repository)(
            accountId = "cash",
            amountCents = 1_000L,
            note = "",
            occurredAtEpoch = 2_000L,
            linkedExpenseGroupId = "   ",
        )

        assertNull(repository.recordedGroup!!.linkedGroupId)
    }

    @Test
    fun recordRefund_creditCardAccount_stillUsesDebitEntry() = runBlocking {
        val repository = RecordingTransactionRepository()

        RecordRefundUseCase(repository)(
            accountId = "credit-card",
            amountCents = 2_500L,
            note = "淘宝退货",
            occurredAtEpoch = 3_000L,
        )

        val entry = repository.recordedEntries.single()
        assertEquals("credit-card", entry.accountId)
        // 信用卡的 DEBIT 表示欠款减少、剩余额度恢复。
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals(2_500L, entry.amountCents)
    }

    @Test(expected = IllegalArgumentException::class)
    fun recordRefund_nonPositiveAmount_isRejected() = runBlocking {
        RecordRefundUseCase(RecordingTransactionRepository())(
            accountId = "bank",
            amountCents = 0L,
            note = "",
            occurredAtEpoch = 4_000L,
        )
    }

    @Test
    fun recordAdjustment_passesTargetInputWithoutEntries() = runBlocking {
        val repository = RecordingTransactionRepository()

        RecordAdjustmentUseCase(repository)(
            accountId = "credit-card",
            targetBalanceCents = 123_456L,
            note = " 对齐年费 ",
            occurredAtEpoch = 5_000L,
        )

        val group = repository.recordedGroup!!
        assertEquals(SemanticType.ADJUSTMENT, group.semanticType)
        assertEquals(Category.ADJUSTMENT, group.category)
        assertNull(group.linkedGroupId)
        assertEquals("对齐年费", group.note)
        assertTrue(repository.recordedEntries.isEmpty())
        assertNull(repository.recordedDebtInput)
        assertEquals(
            AdjustmentInput("credit-card", 123_456L),
            repository.recordedAdjustmentInput,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun recordAdjustment_negativeTarget_isRejected() = runBlocking {
        RecordAdjustmentUseCase(RecordingTransactionRepository())(
            accountId = "bank",
            targetBalanceCents = -1L,
            note = "",
            occurredAtEpoch = 6_000L,
        )
    }

    @Test
    fun updateRefund_rebuildsDebitEntryAndKeepsLink() = runBlocking {
        val repository = RecordingTransactionRepository()

        UpdateRecordUseCase(repository)(
            groupId = "refund-group",
            occurredAtEpoch = 7_000L,
            semanticType = SemanticType.REFUND,
            accountId = "credit-card",
            targetAccountId = null,
            amountCents = 4_000L,
            subCategoryId = null,
            projectId = null,
            linkedGroupId = "expense-group",
            note = "",
        )

        val group = repository.updatedGroup!!
        assertEquals(SemanticType.REFUND, group.semanticType)
        assertEquals(Category.REFUND, group.category)
        assertEquals("expense-group", group.linkedGroupId)
        val entry = repository.updatedEntries.single()
        assertEquals("credit-card", entry.accountId)
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals(4_000L, entry.amountCents)
        assertNull(repository.updatedAdjustmentInput)
    }

    @Test
    fun updateRefund_blankLink_isStoredAsNull() = runBlocking {
        val repository = RecordingTransactionRepository()

        UpdateRecordUseCase(repository)(
            groupId = "refund-group",
            occurredAtEpoch = 8_000L,
            semanticType = SemanticType.REFUND,
            accountId = "bank",
            targetAccountId = null,
            amountCents = 1_000L,
            subCategoryId = null,
            projectId = null,
            linkedGroupId = " ",
            note = "",
        )

        assertNull(repository.updatedGroup!!.linkedGroupId)
    }

    @Test
    fun updateAdjustment_passesTargetInputWithoutEntries() = runBlocking {
        val repository = RecordingTransactionRepository()

        UpdateRecordUseCase(repository)(
            groupId = "adjustment-group",
            occurredAtEpoch = 9_000L,
            semanticType = SemanticType.ADJUSTMENT,
            accountId = "investment",
            targetAccountId = null,
            amountCents = 0L,
            subCategoryId = null,
            projectId = null,
            linkedGroupId = "ignored-group",
            note = "对齐市值",
            targetBalanceCents = 888_800L,
        )

        val group = repository.updatedGroup!!
        assertEquals(SemanticType.ADJUSTMENT, group.semanticType)
        assertEquals(Category.ADJUSTMENT, group.category)
        assertNull(group.linkedGroupId)
        assertTrue(repository.updatedEntries.isEmpty())
        assertEquals(
            AdjustmentInput("investment", 888_800L),
            repository.updatedAdjustmentInput,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun updateAdjustment_missingTarget_isRejected() = runBlocking {
        UpdateRecordUseCase(RecordingTransactionRepository())(
            groupId = "adjustment-group",
            occurredAtEpoch = 10_000L,
            semanticType = SemanticType.ADJUSTMENT,
            accountId = "bank",
            targetAccountId = null,
            amountCents = 0L,
            subCategoryId = null,
            projectId = null,
            linkedGroupId = null,
            note = "",
        )
    }

    private class RecordingTransactionRepository : TransactionRepository {
        var recordedGroup: TransferGroup? = null
        var recordedEntries: List<LedgerEntryDraft> = emptyList()
        var recordedDebtInput: DebtInput? = null
        var recordedAdjustmentInput: AdjustmentInput? = null
        var updatedGroup: TransferGroup? = null
        var updatedEntries: List<LedgerEntryDraft> = emptyList()
        var updatedDebtInput: DebtInput? = null
        var updatedAdjustmentInput: AdjustmentInput? = null

        override suspend fun recordGroup(
            group: TransferGroup,
            entries: List<LedgerEntryDraft>,
            debtInput: DebtInput?,
            adjustmentInput: AdjustmentInput?,
        ) {
            recordedGroup = group
            recordedEntries = entries
            recordedDebtInput = debtInput
            recordedAdjustmentInput = adjustmentInput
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
            updatedAdjustmentInput = adjustmentInput
        }

        override suspend fun deleteGroup(groupId: String) = Unit

        override suspend fun getRecordDetail(groupId: String): RecordDetail? = null

        override fun recentRecordsPagingSource(): PagingSource<Int, RecentRecord> =
            emptyRecentRecordsPagingSource()

        override fun observeRecentExpenses(limit: Int): Flow<List<RecentExpense>> =
            flowOf(emptyList<RecentExpense>())
    }
}
