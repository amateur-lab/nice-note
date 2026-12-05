package lab.amateur.note.data.repository

import androidx.paging.PagingSource
import lab.amateur.note.data.local.dao.CounterpartyDao
import lab.amateur.note.data.local.dao.DebtDao
import lab.amateur.note.data.local.dao.LedgerEntryDao
import lab.amateur.note.data.local.dao.TransferGroupDao
import lab.amateur.note.data.local.entity.toDomain
import lab.amateur.note.data.local.entity.toItem
import lab.amateur.note.data.local.model.RecentRecordRow
import lab.amateur.note.data.paging.MappingPagingSource
import lab.amateur.note.data.transaction.TransactionManager
import lab.amateur.note.domain.model.AdjustmentInput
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
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class TransactionRepositoryImpl @Inject constructor(
    private val transactionManager: TransactionManager,
    private val transferGroupDao: TransferGroupDao,
    private val ledgerEntryDao: LedgerEntryDao,
    private val counterpartyDao: CounterpartyDao,
    private val debtDao: DebtDao,
) : TransactionRepository {

    override suspend fun recordGroup(
        group: TransferGroup,
        entries: List<LedgerEntryDraft>,
        debtInput: DebtInput?,
        adjustmentInput: AdjustmentInput?,
    ) {
        transactionManager.recordGroup(group, entries, debtInput, adjustmentInput)
    }

    override suspend fun updateGroup(
        oldGroupId: String,
        newGroup: TransferGroup,
        entries: List<LedgerEntryDraft>,
        debtInput: DebtInput?,
        adjustmentInput: AdjustmentInput?,
    ) {
        transactionManager.updateGroup(
            oldGroupId,
            newGroup,
            entries,
            debtInput,
            adjustmentInput,
        )
    }

    override suspend fun deleteGroup(groupId: String) {
        transactionManager.deleteGroup(groupId)
    }

    override suspend fun getRecordDetail(groupId: String): RecordDetail? {
        val group = transferGroupDao.getById(groupId) ?: return null
        val entries = ledgerEntryDao.getByGroupId(groupId)
        if (entries.isEmpty()) return null

        val (accountId, targetAccountId) = when (group.semanticType) {
            SemanticType.CREDIT_CARD_REPAY,
            SemanticType.TRANSFER,
            // 历史“投资划转”按转账读取，编辑保存后迁移为 TRANSFER。
            SemanticType.INVEST_TRANSFER -> {
                val from = entries.firstOrNull {
                    it.direction == EntryDirection.CREDIT
                } ?: return null
                val to = entries.firstOrNull {
                    it.direction == EntryDirection.DEBIT
                } ?: return null
                from.accountId to to.accountId
            }

            SemanticType.EXPENSE,
            SemanticType.INCOME,
            SemanticType.INVEST_TRADE,
            SemanticType.DEBT_LEND,
            SemanticType.DEBT_BORROW,
            SemanticType.DEBT_RECEIVE,
            SemanticType.DEBT_REPAY,
            SemanticType.REFUND,
            SemanticType.ADJUSTMENT -> {
                val entry = entries.singleOrNull() ?: return null
                entry.accountId to null
            }

            else -> return null
        }

        // 投资交易的买卖方向由现金分录方向还原：买入 CREDIT，卖出 DEBIT。
        val tradeSide = if (group.semanticType == SemanticType.INVEST_TRADE) {
            when (entries.single().direction) {
                EntryDirection.CREDIT -> TradeSide.BUY
                EntryDirection.DEBIT -> TradeSide.SELL
            }
        } else {
            null
        }

        // 余额调整分录保存逻辑目标余额（信用卡为调整后欠款），用于编辑时回填。
        val targetBalanceCents = if (group.semanticType == SemanticType.ADJUSTMENT) {
            entries.single().balanceAfterCents
        } else {
            null
        }

        val debtEntity = when (group.semanticType) {
            SemanticType.DEBT_LEND,
            SemanticType.DEBT_BORROW -> debtDao.getByIssueGroupId(group.id)

            SemanticType.DEBT_RECEIVE,
            SemanticType.DEBT_REPAY -> group.linkedGroupId?.let {
                debtDao.getByIssueGroupId(it)
            }

            else -> null
        }
        val counterparty = debtEntity?.let { counterpartyDao.getById(it.counterpartyId) }
        val linkedDebt = if (debtEntity != null && counterparty != null) {
            debtEntity.toItem(counterparty.name)
        } else {
            null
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
            tradeSide = tradeSide,
            counterpartyId = counterparty?.id,
            counterpartyName = counterparty?.name,
            dueDateEpoch = debtEntity?.dueDateEpoch,
            linkedDebt = linkedDebt,
            targetBalanceCents = targetBalanceCents,
        )
    }

    override fun observeRecentExpenses(limit: Int): Flow<List<RecentExpense>> =
        transferGroupDao.observeRecentExpenses(limit).map { rows ->
            rows.map { row ->
                RecentExpense(
                    groupId = row.groupId,
                    occurredAtEpoch = row.occurredAtEpoch,
                    amountCents = row.amountCents,
                    note = row.note,
                    accountNames = row.accountNames
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() },
                )
            }
        }

    override fun recentRecordsPagingSource(): PagingSource<Int, RecentRecord> =
        // 逐页把 Room 投影转换为领域模型，原 Key 与失效通知保持不变。
        MappingPagingSource(transferGroupDao.recentRecordsPagingSource()) { row ->
            row.toRecentRecord()
        }
}

/**
 * 主界面最近记录投影 → 领域模型。
 * 投资交易的买卖方向由单条现金分录方向还原：买入 CREDIT，卖出 DEBIT。
 */
private fun RecentRecordRow.toRecentRecord(): RecentRecord {
    val tradeSide = if (semanticType == SemanticType.INVEST_TRADE) {
        when (entryDirection) {
            EntryDirection.CREDIT -> TradeSide.BUY
            EntryDirection.DEBIT -> TradeSide.SELL
            null -> null
        }
    } else {
        null
    }

    return RecentRecord(
        id = id,
        semanticType = semanticType,
        category = category,
        subCategoryId = subCategoryId,
        note = note,
        occurredAtEpoch = occurredAtEpoch,
        amountCents = amountCents,
        accountNames = accountNames
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() },
        tradeSide = tradeSide,
    )
}
