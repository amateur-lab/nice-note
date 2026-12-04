package com.nicenote.domain.usecase

import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.InvestmentTradeDraft
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.RecentRecord
import com.nicenote.domain.model.RecordDetail
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TradeSide
import com.nicenote.domain.model.TransferGroup
import com.nicenote.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertNull(repository.recordedTrade)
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
    fun recordInvestTransfer_writesInvestTransferGroup() = runBlocking {
        val repository = RecordingTransactionRepository()

        RecordInvestTransferUseCase(repository)(
            fromAccountId = "bank",
            investmentAccountId = "invest",
            amountCents = 5_000L,
            note = "",
            occurredAtEpoch = 2_000L,
        )

        val group = repository.recordedGroup!!
        assertEquals(SemanticType.INVEST_TRANSFER, group.semanticType)
        assertEquals(Category.INVEST_TRANSFER, group.category)
        assertEquals(
            listOf("bank" to EntryDirection.CREDIT, "invest" to EntryDirection.DEBIT),
            repository.recordedEntries.map { it.accountId to it.direction },
        )
    }

    @Test
    fun recordInvestBuy_usesFloorAmountAndCreditEntry() = runBlocking {
        val repository = RecordingTransactionRepository()

        RecordInvestmentTradeUseCase(repository)(
            accountId = "invest",
            symbol = " BYD ",
            side = TradeSide.BUY,
            quantityMilli = 1_500L,
            unitPriceCents = 1_001L,
            note = "",
            occurredAtEpoch = 3_000L,
        )

        val group = repository.recordedGroup!!
        assertEquals(SemanticType.INVEST_TRADE, group.semanticType)
        assertEquals(Category.INVEST_TRADE, group.category)
        val entry = repository.recordedEntries.single()
        assertEquals(EntryDirection.CREDIT, entry.direction)
        assertEquals(1_501L, entry.amountCents)

        val trade = repository.recordedTrade!!
        assertEquals("BYD", trade.symbol)
        assertEquals(1_501L, trade.amountCents)
        assertEquals(1_500L, trade.quantityMilli)
        assertEquals(1_001L, trade.unitPriceCents)
    }

    @Test
    fun recordInvestSell_usesDebitEntry() = runBlocking {
        val repository = RecordingTransactionRepository()

        RecordInvestmentTradeUseCase(repository)(
            accountId = "invest",
            symbol = "BYD",
            side = TradeSide.SELL,
            quantityMilli = 500L,
            unitPriceCents = 3_000L,
            note = "",
            occurredAtEpoch = 4_000L,
        )

        assertEquals(EntryDirection.DEBIT, repository.recordedEntries.single().direction)
        assertEquals(1_500L, repository.recordedTrade?.amountCents)
    }

    @Test(expected = IllegalArgumentException::class)
    fun recordInvestTrade_amountRoundsToZero_isRejected() = runBlocking {
        RecordInvestmentTradeUseCase(RecordingTransactionRepository())(
            accountId = "invest",
            symbol = "BYD",
            side = TradeSide.BUY,
            quantityMilli = 1L,
            unitPriceCents = 1L,
            note = "",
            occurredAtEpoch = 5_000L,
        )
    }

    @Test
    fun updateInvestTrade_passesRecomputedAmountAndPositionDraft() = runBlocking {
        val repository = RecordingTransactionRepository()

        UpdateRecordUseCase(repository)(
            groupId = "group-1",
            occurredAtEpoch = 6_000L,
            semanticType = SemanticType.INVEST_TRADE,
            accountId = "invest",
            targetAccountId = null,
            amountCents = 1L,
            subCategoryId = null,
            projectId = null,
            linkedGroupId = null,
            note = "",
            tradeSymbol = "BYD",
            tradeSide = TradeSide.SELL,
            quantityMilli = 500L,
            unitPriceCents = 3_000L,
        )

        assertEquals(EntryDirection.DEBIT, repository.updatedEntries.single().direction)
        assertEquals(1_500L, repository.updatedEntries.single().amountCents)
        val trade = repository.updatedTrade
        assertNotNull(trade)
        assertEquals(1_500L, trade?.amountCents)
        assertEquals(TradeSide.SELL, trade?.side)
    }

    private class RecordingTransactionRepository : TransactionRepository {
        var recordedGroup: TransferGroup? = null
        var recordedEntries: List<LedgerEntryDraft> = emptyList()
        var recordedTrade: InvestmentTradeDraft? = null
        var updatedEntries: List<LedgerEntryDraft> = emptyList()
        var updatedTrade: InvestmentTradeDraft? = null

        override suspend fun recordGroup(
            group: TransferGroup,
            entries: List<LedgerEntryDraft>,
            positionTrade: InvestmentTradeDraft?,
        ) {
            recordedGroup = group
            recordedEntries = entries
            recordedTrade = positionTrade
        }

        override suspend fun updateGroup(
            oldGroupId: String,
            newGroup: TransferGroup,
            entries: List<LedgerEntryDraft>,
            positionTrade: InvestmentTradeDraft?,
        ) {
            updatedEntries = entries
            updatedTrade = positionTrade
        }

        override suspend fun deleteGroup(groupId: String) = Unit

        override suspend fun getRecordDetail(groupId: String): RecordDetail? = null

        override fun observeRecentRecords(limit: Int): Flow<List<RecentRecord>> =
            flowOf(emptyList<RecentRecord>())
    }
}
