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
import lab.amateur.note.domain.model.TradeSide
import lab.amateur.note.domain.model.TransferGroup
import lab.amateur.note.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordInvestmentUseCasesTest {

    @Test
    fun recordTransfer_writesCreditAndDebitEntries() = runBlocking {
        val repository = RecordingTransactionRepository()
        val useCase = RecordTransferUseCase(repository)

        useCase(
            fromAccountId = "from",
            toAccountId = "to",
            amountCents = 10_000L,
            note = " 转账 ",
            occurredAtEpoch = 1_000L,
        )

        val group = repository.recordedGroup!!
        assertEquals(SemanticType.TRANSFER, group.semanticType)
        assertEquals(Category.TRANSFER, group.category)
        assertEquals("转账", group.note)
        val entries = repository.recordedEntries
        assertEquals(2, entries.size)
        assertEquals("from", entries[0].accountId)
        assertEquals(EntryDirection.CREDIT, entries[0].direction)
        assertEquals("to", entries[1].accountId)
        assertEquals(EntryDirection.DEBIT, entries[1].direction)
    }

    @Test(expected = IllegalArgumentException::class)
    fun recordTransfer_sameAccount_isRejected() = runBlocking {
        RecordTransferUseCase(RecordingTransactionRepository())(
            fromAccountId = "same",
            toAccountId = "same",
            amountCents = 100L,
            note = "",
            occurredAtEpoch = 1_000L,
        )
    }

    @Test
    fun updateLegacyInvestTransfer_migratesToTransfer() = runBlocking {
        val repository = RecordingTransactionRepository()

        UpdateRecordUseCase(repository)(
            groupId = "legacy-invest-transfer",
            occurredAtEpoch = 2_000L,
            semanticType = SemanticType.INVEST_TRANSFER,
            accountId = "bank",
            targetAccountId = "invest",
            amountCents = 5_000L,
            subCategoryId = null,
            projectId = null,
            linkedGroupId = null,
            note = "",
        )

        val group = repository.updatedGroup!!
        assertEquals(SemanticType.TRANSFER, group.semanticType)
        assertEquals(Category.TRANSFER, group.category)
        assertEquals(
            listOf("bank" to EntryDirection.CREDIT, "invest" to EntryDirection.DEBIT),
            repository.updatedEntries.map { it.accountId to it.direction },
        )
    }

    @Test
    fun recordInvestBuy_writesSingleCreditEntry() = runBlocking {
        val repository = RecordingTransactionRepository()

        RecordInvestmentTradeUseCase(repository)(
            accountId = "invest",
            side = TradeSide.BUY,
            amountCents = 5_000L,
            note = " 买入 ",
            occurredAtEpoch = 3_000L,
        )

        val group = repository.recordedGroup!!
        assertEquals(SemanticType.INVEST_TRADE, group.semanticType)
        assertEquals(Category.INVEST_TRADE, group.category)
        assertEquals("买入", group.note)
        val entry = repository.recordedEntries.single()
        assertEquals("invest", entry.accountId)
        assertEquals(EntryDirection.CREDIT, entry.direction)
        assertEquals(5_000L, entry.amountCents)
    }

    @Test
    fun recordInvestSell_writesSingleDebitEntry() = runBlocking {
        val repository = RecordingTransactionRepository()

        RecordInvestmentTradeUseCase(repository)(
            accountId = "invest",
            side = TradeSide.SELL,
            amountCents = 5_500L,
            note = "",
            occurredAtEpoch = 4_000L,
        )

        val entry = repository.recordedEntries.single()
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals(5_500L, entry.amountCents)
    }

    @Test(expected = IllegalArgumentException::class)
    fun recordInvestTrade_nonPositiveAmount_isRejected() = runBlocking {
        RecordInvestmentTradeUseCase(RecordingTransactionRepository())(
            accountId = "invest",
            side = TradeSide.BUY,
            amountCents = 0L,
            note = "",
            occurredAtEpoch = 5_000L,
        )
    }

    @Test
    fun updateInvestSell_usesDebitEntry() = runBlocking {
        val repository = RecordingTransactionRepository()

        UpdateRecordUseCase(repository)(
            groupId = "group-1",
            occurredAtEpoch = 6_000L,
            semanticType = SemanticType.INVEST_TRADE,
            accountId = "invest",
            targetAccountId = null,
            amountCents = 5_500L,
            subCategoryId = null,
            projectId = null,
            linkedGroupId = null,
            note = "",
            tradeSide = TradeSide.SELL,
        )

        val entry = repository.updatedEntries.single()
        assertEquals(EntryDirection.DEBIT, entry.direction)
        assertEquals(5_500L, entry.amountCents)
    }

    private class RecordingTransactionRepository : TransactionRepository {
        var recordedGroup: TransferGroup? = null
        var recordedEntries: List<LedgerEntryDraft> = emptyList()
        var updatedGroup: TransferGroup? = null
        var updatedEntries: List<LedgerEntryDraft> = emptyList()

        override suspend fun recordGroup(
            group: TransferGroup,
            entries: List<LedgerEntryDraft>,
            debtInput: DebtInput?,
            adjustmentInput: AdjustmentInput?,
        ) {
            recordedGroup = group
            recordedEntries = entries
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
        }

        override suspend fun deleteGroup(groupId: String) = Unit

        override suspend fun getRecordDetail(groupId: String): RecordDetail? = null

        override fun recentRecordsPagingSource(): PagingSource<Int, RecentRecord> =
            emptyRecentRecordsPagingSource()

        override fun observeRecentExpenses(limit: Int): Flow<List<RecentExpense>> =
            flowOf(emptyList<RecentExpense>())
    }
}
