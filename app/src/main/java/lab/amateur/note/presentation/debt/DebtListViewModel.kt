package lab.amateur.note.presentation.debt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.model.DebtItem
import lab.amateur.note.domain.usecase.GetOpenDebtsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 债务明细页（FR-06.3）：未结清应收/应还合计与明细。
 * 明细按往来对象名称、到期日排序，无到期日排在同往来对象末尾；
 * 应收款与应还款分开展示，金额合计只统计 OPEN 债务未结清余额。
 */
data class DebtListUiState(
    val isLoading: Boolean = true,
    val receivableCents: Long = 0L,
    val payableCents: Long = 0L,
    val receivableDebts: List<DebtItem> = emptyList(),
    val payableDebts: List<DebtItem> = emptyList(),
)

@HiltViewModel
class DebtListViewModel @Inject constructor(
    getOpenDebts: GetOpenDebtsUseCase,
) : ViewModel() {

    val uiState: StateFlow<DebtListUiState> = getOpenDebts()
        .map { debts -> debts.toDebtListUiState() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DebtListUiState(),
        )
}

/** 将未结清债务拆分为应收/应还两组，并按往来对象、到期日排序。 */
internal fun List<DebtItem>.toDebtListUiState(): DebtListUiState {
    val sorted = sortedWith(
        compareBy<DebtItem> { it.counterpartyName }
            .thenBy { it.dueDateEpoch ?: Long.MAX_VALUE }
            .thenBy { it.debtId },
    )
    val receivable = sorted.filter { it.direction == DebtDirection.LEND }
    val payable = sorted.filter { it.direction == DebtDirection.BORROW }
    return DebtListUiState(
        isLoading = false,
        receivableCents = receivable.sumOf { it.remainingCents },
        payableCents = payable.sumOf { it.remainingCents },
        receivableDebts = receivable,
        payableDebts = payable,
    )
}
