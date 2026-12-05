package com.nicenote.presentation.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nicenote.domain.model.Account
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.CategoryAmount
import com.nicenote.domain.model.DashboardData
import com.nicenote.domain.model.DashboardRangeOption
import com.nicenote.domain.model.DashboardTimeRange
import com.nicenote.domain.usecase.GetDashboardUseCase
import com.nicenote.domain.usecase.GetSubCategoriesUseCase
import com.nicenote.presentation.util.displayName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import javax.inject.Inject

data class DashboardUiState(
    val isLoading: Boolean = true,
    val totalAssetsCents: Long = 0,
    val totalLiabilitiesCents: Long = 0,
    val netAssetsCents: Long = 0,
    /** 统计区当前时间选项；顶部资产/负债为快照，不受此选项影响。 */
    val rangeOption: DashboardRangeOption = DashboardRangeOption.THIS_MONTH,
    val customStartDate: LocalDate? = null,
    val customEndDate: LocalDate? = null,
    val periodSummary: PeriodSummaryUiState = PeriodSummaryUiState(),
    val expenseCategories: List<CategoryShareUiState> = emptyList(),
    val incomeCategories: List<CategoryShareUiState> = emptyList(),
    val investmentSummary: InvestmentSummaryUiState = InvestmentSummaryUiState(),
    val accountGroups: List<AccountGroupUiState> = emptyList(),
    val debtSummary: DebtSummaryUiState = DebtSummaryUiState(),
)

data class DebtSummaryUiState(
    val receivableCents: Long = 0,
    val payableCents: Long = 0,
    val receivableCount: Int = 0,
    val payableCount: Int = 0,
)

data class PeriodSummaryUiState(
    val incomeCents: Long = 0,
    val expenseCents: Long = 0,
    val balanceCents: Long = 0,
)

data class CategoryShareUiState(
    val subCategoryId: String?,
    val label: String,
    val amountCents: Long,
    val percent: Int,
)

data class InvestmentSummaryUiState(
    val totalBalanceCents: Long = 0,
    val buyCents: Long = 0,
    val sellCents: Long = 0,
    val transferInCents: Long = 0,
    val transferOutCents: Long = 0,
)

/**
 * 账户列表行（FR-06.2）：账户快照 + 该账户最近一笔分录时间。
 * lastEntryAtEpoch 为 null 表示账户还没有任何流水。
 */
data class DashboardAccountUiState(
    val account: Account,
    val lastEntryAtEpoch: Long?,
)

data class AccountGroupUiState(
    val type: AccountType,
    val title: String,
    val accounts: List<DashboardAccountUiState>,
    val totalCents: Long,
)

private val accountGroupOrder = listOf(
    AccountType.BANK_DEBIT,
    AccountType.CASH,
    AccountType.CREDIT,
    AccountType.INVESTMENT,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    getDashboard: GetDashboardUseCase,
    getSubCategories: GetSubCategoriesUseCase,
) : ViewModel() {

    /**
     * 仅供卡片级收支/分类/投资统计使用的时间筛选。
     * 总资产、总负债、应收/应付与账户列表均为当前快照，不受影响。
     */
    private val selectedTimeRange = MutableStateFlow(DashboardTimeRange())

    val uiState: StateFlow<DashboardUiState> = combine(
        // 区间与查询结果成对发射，避免切换时标题与数据短暂不一致。
        selectedTimeRange.flatMapLatest { range ->
            getDashboard(range).map { dashboard -> dashboard to range }
        },
        getSubCategories(),
    ) { (dashboard, range), subCategories ->
        dashboard.toUiState(
            subCategoryNames = subCategories.associate { it.id to it.name },
            selectedRange = range,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState(),
    )

    /** 本月/本年/至今可直接生效；自定义需等待日期范围选择确认。 */
    fun onRangeOptionSelected(option: DashboardRangeOption) {
        if (option == DashboardRangeOption.CUSTOM) return
        selectedTimeRange.update { it.copy(option = option) }
    }

    fun onCustomRangeSelected(startDate: LocalDate, endDate: LocalDate) {
        selectedTimeRange.value = DashboardTimeRange(
            option = DashboardRangeOption.CUSTOM,
            customStartDate = startDate,
            customEndDate = endDate,
        )
    }
}

/** 统计区时间选项的界面文案。 */
val DashboardRangeOption.label: String
    get() = when (this) {
        DashboardRangeOption.THIS_MONTH -> "本月"
        DashboardRangeOption.THIS_YEAR -> "本年"
        DashboardRangeOption.UP_TO_NOW -> "至今"
        DashboardRangeOption.CUSTOM -> "自定义"
    }

private fun DashboardData.toUiState(
    subCategoryNames: Map<String, String>,
    selectedRange: DashboardTimeRange,
): DashboardUiState {
    // 总资产/总负债/净资产为当前快照，口径与主界面资产卡片共用（technical-design.md §6）。
    val snapshot = assetSnapshot()

    val groups = accountGroupOrder.mapNotNull { type ->
        val members = accounts.filter { it.type == type }
        if (members.isEmpty()) {
            null
        } else {
            AccountGroupUiState(
                type = type,
                title = type.displayName(),
                accounts = members.map { account ->
                    DashboardAccountUiState(
                        account = account,
                        lastEntryAtEpoch = lastEntryAtEpochByAccountId[account.id],
                    )
                },
                totalCents = members.sumOf { it.balanceCents },
            )
        }
    }

    val expenseCategoryItems = expenseCategories.toCategoryShareItems(subCategoryNames)
    val incomeCategoryItems = incomeCategories.toCategoryShareItems(subCategoryNames)

    return DashboardUiState(
        isLoading = false,
        totalAssetsCents = snapshot.totalAssetsCents,
        totalLiabilitiesCents = snapshot.totalLiabilitiesCents,
        netAssetsCents = snapshot.netAssetsCents,
        rangeOption = selectedRange.option,
        customStartDate = selectedRange.customStartDate,
        customEndDate = selectedRange.customEndDate,
        periodSummary = PeriodSummaryUiState(
            incomeCents = periodSummary.incomeCents,
            expenseCents = periodSummary.expenseCents,
            balanceCents = periodSummary.balanceCents,
        ),
        expenseCategories = expenseCategoryItems,
        incomeCategories = incomeCategoryItems,
        investmentSummary = InvestmentSummaryUiState(
            totalBalanceCents = investmentSummary.totalBalanceCents,
            buyCents = investmentSummary.buyCents,
            sellCents = investmentSummary.sellCents,
            transferInCents = investmentSummary.transferInCents,
            transferOutCents = investmentSummary.transferOutCents,
        ),
        accountGroups = groups,
        debtSummary = DebtSummaryUiState(
            receivableCents = debtSummary.receivableCents,
            payableCents = debtSummary.payableCents,
            receivableCount = debtSummary.receivableCount,
            payableCount = debtSummary.payableCount,
        ),
    )
}

/** 将同一区间的分类金额换算为展示项与占比；收入、支出共用。 */
private fun List<CategoryAmount>.toCategoryShareItems(
    subCategoryNames: Map<String, String>,
): List<CategoryShareUiState> {
    val totalCents = sumOf { it.amountCents }
    return map { category ->
        CategoryShareUiState(
            subCategoryId = category.subCategoryId,
            label = category.subCategoryId
                ?.let { id -> subCategoryNames[id] ?: id }
                ?: "未分类",
            amountCents = category.amountCents,
            percent = if (totalCents > 0) {
                ((category.amountCents * 100 + totalCents / 2) / totalCents)
                    .toInt()
                    .coerceIn(0, 100)
            } else {
                0
            },
        )
    }
}
