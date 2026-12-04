package com.nicenote.presentation.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nicenote.domain.model.Account
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.DashboardData
import com.nicenote.domain.usecase.GetDashboardUseCase
import com.nicenote.domain.usecase.GetSubCategoriesUseCase
import com.nicenote.presentation.util.displayName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

data class DashboardUiState(
    val isLoading: Boolean = true,
    val totalAssetsCents: Long = 0,
    val totalLiabilitiesCents: Long = 0,
    val netAssetsCents: Long = 0,
    val monthLabel: String = "",
    val monthlySummary: MonthlySummaryUiState = MonthlySummaryUiState(),
    val categoryExpenses: List<CategoryExpenseUiState> = emptyList(),
    val accountGroups: List<AccountGroupUiState> = emptyList(),
    val debtSummary: DebtSummaryUiState = DebtSummaryUiState(),
)

data class DebtSummaryUiState(
    val receivableCents: Long = 0,
    val payableCents: Long = 0,
    val receivableCount: Int = 0,
    val payableCount: Int = 0,
)

data class MonthlySummaryUiState(
    val incomeCents: Long = 0,
    val expenseCents: Long = 0,
    val balanceCents: Long = 0,
)

data class CategoryExpenseUiState(
    val subCategoryId: String?,
    val label: String,
    val amountCents: Long,
    val percent: Int,
)

data class AccountGroupUiState(
    val type: AccountType,
    val title: String,
    val accounts: List<Account>,
    val totalCents: Long,
    /** 投资分组内按账户索引的本月买卖金额；其他分组为空。 */
    val investmentFlows: Map<String, InvestmentFlowUiState> = emptyMap(),
)

data class InvestmentFlowUiState(
    val buyCents: Long,
    val sellCents: Long,
)

private val accountGroupOrder = listOf(
    AccountType.BANK_DEBIT,
    AccountType.CASH,
    AccountType.CREDIT,
    AccountType.INVESTMENT,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    getDashboard: GetDashboardUseCase,
    getSubCategories: GetSubCategoriesUseCase,
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = combine(
        getDashboard(),
        getSubCategories(),
    ) { dashboard, subCategories ->
        dashboard.toUiState(subCategories.associate { it.id to it.name })
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState(),
    )
}

private fun DashboardData.toUiState(
    subCategoryNames: Map<String, String>,
): DashboardUiState {
    // 总资产 = 借记卡 + 现金 + 投资账户现金（应收款不计入，technical-design.md §6）。
    // 总负债 = 信用卡当前欠款 + 未结清借入债务（应还款）。
    val totalAssetsCents = accounts
        .filter { it.type != AccountType.CREDIT }
        .sumOf { it.balanceCents }
    val totalLiabilitiesCents = accounts
        .filter { it.type == AccountType.CREDIT }
        .sumOf { it.balanceCents } + debtSummary.payableCents

    val investmentFlowsByAccount = investmentFlows.associate { flow ->
        flow.accountId to InvestmentFlowUiState(
            buyCents = flow.buyCents,
            sellCents = flow.sellCents,
        )
    }

    val groups = accountGroupOrder.mapNotNull { type ->
        val members = accounts.filter { it.type == type }
        if (members.isEmpty()) {
            null
        } else {
            AccountGroupUiState(
                type = type,
                title = type.displayName(),
                accounts = members,
                totalCents = members.sumOf { it.balanceCents },
                investmentFlows = if (type == AccountType.INVESTMENT) {
                    investmentFlowsByAccount
                } else {
                    emptyMap()
                },
            )
        }
    }

    val month = Instant.ofEpochMilli(monthStartEpoch).atZone(ZoneId.systemDefault())
    val categoryTotalCents = categoryExpenses.sumOf { it.amountCents }
    val categoryItems = categoryExpenses.map { category ->
        CategoryExpenseUiState(
            subCategoryId = category.subCategoryId,
            label = category.subCategoryId
                ?.let { id -> subCategoryNames[id] ?: id }
                ?: "未分类",
            amountCents = category.amountCents,
            percent = if (categoryTotalCents > 0) {
                ((category.amountCents * 100 + categoryTotalCents / 2) / categoryTotalCents)
                    .toInt()
                    .coerceIn(0, 100)
            } else {
                0
            },
        )
    }

    return DashboardUiState(
        isLoading = false,
        totalAssetsCents = totalAssetsCents,
        totalLiabilitiesCents = totalLiabilitiesCents,
        netAssetsCents = totalAssetsCents - totalLiabilitiesCents,
        monthLabel = "${month.year}年${month.monthValue}月",
        monthlySummary = MonthlySummaryUiState(
            incomeCents = monthlySummary.incomeCents,
            expenseCents = monthlySummary.expenseCents,
            balanceCents = monthlySummary.balanceCents,
        ),
        categoryExpenses = categoryItems,
        accountGroups = groups,
        debtSummary = DebtSummaryUiState(
            receivableCents = debtSummary.receivableCents,
            payableCents = debtSummary.payableCents,
            receivableCount = debtSummary.receivableCount,
            payableCount = debtSummary.payableCount,
        ),
    )
}
