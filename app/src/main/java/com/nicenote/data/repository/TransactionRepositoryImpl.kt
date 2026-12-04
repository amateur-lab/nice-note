package com.nicenote.data.repository

import com.nicenote.data.local.dao.InvestmentTradeDao
import com.nicenote.data.local.dao.LedgerEntryDao
import com.nicenote.data.local.dao.TransferGroupDao
import com.nicenote.data.transaction.TransactionManager
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.InvestmentTradeDraft
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.RecentRecord
import com.nicenote.domain.model.RecordDetail
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TransferGroup
import com.nicenote.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class TransactionRepositoryImpl @Inject constructor(
    private val transactionManager: TransactionManager,
    private val transferGroupDao: TransferGroupDao,
    private val ledgerEntryDao: LedgerEntryDao,
    private val investmentTradeDao: InvestmentTradeDao,
) : TransactionRepository {

    override suspend fun recordGroup(
        group: TransferGroup,
        entries: List<LedgerEntryDraft>,
        positionTrade: InvestmentTradeDraft?,
    ) {
        transactionManager.recordGroup(group, entries, positionTrade)
    }

    override suspend fun updateGroup(
        oldGroupId: String,
        newGroup: TransferGroup,
        entries: List<LedgerEntryDraft>,
        positionTrade: InvestmentTradeDraft?,
    ) {
        transactionManager.updateGroup(oldGroupId, newGroup, entries, positionTrade)
    }

    override suspend fun deleteGroup(groupId: String) {
        transactionManager.deleteGroup(groupId)
    }

    override suspend fun getRecordDetail(groupId: String): RecordDetail? {
        val group = transferGroupDao.getById(groupId) ?: return null
        val entries = ledgerEntryDao.getByGroupId(groupId)
        if (entries.isEmpty()) return null
        val trade = investmentTradeDao.getByGroupId(groupId)

        val (accountId, targetAccountId): Pair<String, String?> = when (group.semanticType) {
            SemanticType.CREDIT_CARD_REPAY,
            SemanticType.TRANSFER,
            SemanticType.INVEST_TRANSFER -> {
                val from = entries.firstOrNull {
                    it.direction == EntryDirection.CREDIT
                } ?: return null
                val to = entries.firstOrNull {
                    it.direction == EntryDirection.DEBIT
                } ?: return null
                from.accountId to to.accountId
            }

            SemanticType.EXPENSE, SemanticType.INCOME -> {
                val entry = entries.firstOrNull() ?: return null
                entry.accountId to null
            }

            SemanticType.INVEST_TRADE -> {
                val entry = entries.singleOrNull() ?: return null
                if (trade == null) return null
                entry.accountId to null
            }

            else -> return null
        }

        return RecordDetail(
            groupId = group.id,
            timestampText = group.timestampText,
            occurredAtEpoch = group.occurredAtEpoch,
            semanticType = group.semanticType,
            subCategoryId = group.subCategoryId,
            projectId = group.projectId,
            linkedGroupId = group.linkedGroupId,
            note = group.note,
            amountCents = entries.maxOf { it.amountCents },
            accountId = accountId,
            targetAccountId = targetAccountId,
            tradeSymbol = trade?.symbol,
            tradeSide = trade?.side,
            quantityMilli = trade?.quantityMilli,
            unitPriceCents = trade?.unitPriceCents,
        )
    }

    override fun observeRecentRecords(limit: Int): Flow<List<RecentRecord>> =
        transferGroupDao.observeRecent(limit).map { rows ->
            rows.map { row ->
                RecentRecord(
                    id = row.id,
                    semanticType = row.semanticType,
                    category = row.category,
                    subCategoryId = row.subCategoryId,
                    note = row.note,
                    occurredAtEpoch = row.occurredAtEpoch,
                    amountCents = row.amountCents,
                    accountNames = row.accountNames
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() },
                    tradeSymbol = row.tradeSymbol,
                )
            }
        }
}
