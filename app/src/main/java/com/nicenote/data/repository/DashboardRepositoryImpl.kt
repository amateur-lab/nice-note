package com.nicenote.data.repository

import com.nicenote.data.local.dao.AccountDao
import com.nicenote.data.local.dao.TransferGroupDao
import com.nicenote.data.local.entity.toDomain
import com.nicenote.domain.model.CategoryExpense
import com.nicenote.domain.model.DashboardData
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.InvestmentFlow
import com.nicenote.domain.model.MonthlySummary
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.repository.DashboardRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

class DashboardRepositoryImpl @Inject constructor(
    private val accountDao: AccountDao,
    private val transferGroupDao: TransferGroupDao,
) : DashboardRepository {

    override fun observeDashboard(
        monthStartEpoch: Long,
        monthEndEpoch: Long,
    ): Flow<DashboardData> = combine(
        accountDao.observeAll(),
        transferGroupDao.observeMonthlyTotals(monthStartEpoch, monthEndEpoch),
        transferGroupDao.observeExpenseBySubCategory(monthStartEpoch, monthEndEpoch),
        transferGroupDao.observeInvestmentFlows(monthStartEpoch, monthEndEpoch),
    ) { accountEntities, totals, categoryRows, investmentRows ->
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

        val investmentFlows = investmentRows
            .groupBy { it.accountId }
            .map { (accountId, rows) ->
                InvestmentFlow(
                    accountId = accountId,
                    buyCents = rows
                        .firstOrNull { it.direction == EntryDirection.CREDIT }
                        ?.totalCents
                        ?: 0L,
                    sellCents = rows
                        .firstOrNull { it.direction == EntryDirection.DEBIT }
                        ?.totalCents
                        ?: 0L,
                )
            }

        DashboardData(
            monthStartEpoch = monthStartEpoch,
            accounts = accountEntities.map { it.toDomain() },
            monthlySummary = MonthlySummary(
                incomeCents = incomeCents,
                // BR-07：退款冲减支出，可能出现月度净支出为负（退往月款项）
                expenseCents = grossExpenseCents - refundCents,
            ),
            categoryExpenses = categoryRows.map { row ->
                CategoryExpense(
                    subCategoryId = row.subCategoryId,
                    amountCents = row.totalCents,
                )
            },
            investmentFlows = investmentFlows,
        )
    }
}
