package com.nicenote.domain.usecase

import com.nicenote.domain.model.RecentExpense
import com.nicenote.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * 最近支出记录：退款/报销表单的“关联原支出”下拉数据源。
 */
class GetRecentExpensesUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    operator fun invoke(limit: Int = 20): Flow<List<RecentExpense>> =
        transactionRepository.observeRecentExpenses(limit)
}
