package com.nicenote.data.repository

import com.nicenote.data.local.dao.AccountDao
import com.nicenote.data.local.dao.DebtDao
import com.nicenote.data.local.dao.TransferGroupDao
import com.nicenote.data.local.entity.toDomain
import com.nicenote.domain.model.CategoryExpense
import com.nicenote.domain.model.DashboardData
import com.nicenote.domain.model.DebtDirection
import com.nicenote.domain.model.DebtSummary
import com.nicenote.domain.model.InvestmentSummary
import com.nicenote.domain.model.PeriodSummary
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.repository.DashboardRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

class DashboardRepositoryImpl @Inject constructor(
    private val accountDao: AccountDao,
    private val transferGroupDao: TransferGroupDao,
    private val debtDao: DebtDao,
) : DashboardRepository {

    override fun observeDashboard(
        startEpoch: Long,
        endEpoch: Long,
    ): Flow<DashboardData> = combine(
        accountDao.observeAll(),
        transferGroupDao.observeSemanticTotals(startEpoch, endEpoch),
        transferGroupDao.observeExpenseBySubCategory(startEpoch, endEpoch),
        transferGroupDao.observeInvestmentSummary(startEpoch, endEpoch),
        debtDao.observeOpenTotals(),
    ) { accountEntities, totals, categoryRows, investmentSummary, debtTotals ->
        val incomeCents = totals
            .firstOrNull { it.semanticType == SemanticType.INCOME }
            ?.totalCents
            ?: 0L
        val grossExpenseCents = totals
            .firstOrNull { it.semanticType == SemanticType.EXPENSE }
            ?.totalCents
            ?: 0L
        val refundCents = totals
            .firstOrNull { it.semanticType == SemanticType.REFUND }
            ?.totalCents
            ?: 0L

        val receivable = debtTotals.firstOrNull {
            it.direction == DebtDirection.LEND
        }
        val payable = debtTotals.firstOrNull {
            it.direction == DebtDirection.BORROW
        }

        DashboardData(
            accounts = accountEntities.map { it.toDomain() },
            periodSummary = PeriodSummary(
                incomeCents = incomeCents,
                // BR-07：退款冲减支出，可能出现区间净支出为负（退往期款项）
                expenseCents = grossExpenseCents - refundCents,
            ),
            categoryExpenses = categoryRows.map { row ->
                CategoryExpense(
                    subCategoryId = row.subCategoryId,
                    amountCents = row.totalCents,
                )
            },
            investmentSummary = InvestmentSummary(
                totalBalanceCents = investmentSummary.totalBalanceCents,
                buyCents = investmentSummary.buyCents,
                sellCents = investmentSummary.sellCents,
            ),
            debtSummary = DebtSummary(
                receivableCents = receivable?.totalCents ?: 0L,
                payableCents = payable?.totalCents ?: 0L,
                receivableCount = receivable?.debtCount ?: 0,
                payableCount = payable?.debtCount ?: 0,
            ),
        )
    }
}
