package com.nicenote.data.repository

import com.nicenote.data.local.dao.AccountDao
import com.nicenote.data.local.dao.DebtDao
import com.nicenote.data.local.dao.TransferGroupDao
import com.nicenote.data.local.entity.toDomain
import com.nicenote.data.local.model.SubCategoryTotalRow
import com.nicenote.domain.model.CategoryAmount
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
    ): Flow<DashboardData> {
        // 收入/支出分类共用同一个统计区间，先合并为 Pair，避免超过 combine 的 5 流重载。
        val categoryTotals = combine(
            transferGroupDao.observeExpenseBySubCategory(startEpoch, endEpoch),
            transferGroupDao.observeIncomeBySubCategory(startEpoch, endEpoch),
        ) { expenseRows, incomeRows -> expenseRows to incomeRows }

        return combine(
            accountDao.observeAll(),
            transferGroupDao.observeSemanticTotals(startEpoch, endEpoch),
            categoryTotals,
            transferGroupDao.observeInvestmentSummary(startEpoch, endEpoch),
            debtDao.observeOpenTotals(),
        ) { accountEntities, totals, categories, investmentSummary, debtTotals ->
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

            val (expenseRows, incomeRows) = categories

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
                expenseCategories = expenseRows.toCategoryAmounts(),
                incomeCategories = incomeRows.toCategoryAmounts(),
                investmentSummary = InvestmentSummary(
                    totalBalanceCents = investmentSummary.totalBalanceCents,
                    buyCents = investmentSummary.buyCents,
                    sellCents = investmentSummary.sellCents,
                    transferInCents = investmentSummary.transferInCents,
                    transferOutCents = investmentSummary.transferOutCents,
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
}

private fun List<SubCategoryTotalRow>.toCategoryAmounts(): List<CategoryAmount> =
    map { row ->
        CategoryAmount(
            subCategoryId = row.subCategoryId,
            amountCents = row.totalCents,
        )
    }
