package lab.amateur.note.presentation.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.CategoryAmount
import lab.amateur.note.domain.model.DashboardData
import lab.amateur.note.domain.model.DashboardRangeOption
import lab.amateur.note.domain.model.DashboardTimeRange
import lab.amateur.note.domain.usecase.GetDashboardUseCase
import lab.amateur.note.domain.usecase.GetSubCategoriesUseCase
import lab.amateur.note.presentation.util.displayName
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
    /** 收支/分类统计区当前时间选项；顶部资产/负债为快照，不受此选项影响。 */
    val rangeOption: DashboardRangeOption = DashboardRangeOption.THIS_MONTH,
    val customStartDate: LocalDate? = null,
    val customEndDate: LocalDate? = null,
    /** 投资透视独立的时间选项；仅作用于投资期间转入/转出与买入/卖出。 */
    val investmentRangeOption: DashboardRangeOption = DashboardRangeOption.THIS_MONTH,
    val investmentCustomStartDate: LocalDate? = null,
    val investmentCustomEndDate: LocalDate? = null,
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

/** 收支与投资各自独立的统计区间，成对驱动一次账户透视查询。 */
private data class SelectedRanges(
    val expense: DashboardTimeRange,
    val investment: DashboardTimeRange,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    getDashboard: GetDashboardUseCase,
    getSubCategories: GetSubCategoriesUseCase,
) : ViewModel() {

    /**
     * 收支/分类统计区间与投资统计区间相互独立。
     * 总资产、总负债、应收/应付、总投资资产与账户列表均为当前快照，不受影响。
     */
    private val selectedTimeRange = MutableStateFlow(DashboardTimeRange())
    private val selectedInvestmentTimeRange = MutableStateFlow(DashboardTimeRange())

    private val selectedRanges = combine(
        selectedTimeRange,
        selectedInvestmentTimeRange,
    ) { expense, investment ->
        SelectedRanges(expense = expense, investment = investment)
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        // 区间与查询结果成对发射，避免切换时标题与数据短暂不一致。
        selectedRanges.flatMapLatest { ranges ->
            getDashboard(ranges.expense, ranges.investment).map { dashboard ->
                dashboard to ranges
            }
        },
        getSubCategories(),
    ) { (dashboard, ranges), subCategories ->
        dashboard.toUiState(
            subCategoryNames = subCategories.associate { it.id to it.name },
            selectedRange = ranges.expense,
            investmentRange = ranges.investment,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState(),
    )

    /** 收支区间：本月/本年/至今可直接生效；自定义需等待日期范围选择确认。 */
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

    /** 投资区间：独立于收支区间，本月/本年/至今可直接生效。 */
    fun onInvestmentRangeOptionSelected(option: DashboardRangeOption) {
        if (option == DashboardRangeOption.CUSTOM) return
        selectedInvestmentTimeRange.update { it.copy(option = option) }
    }

    fun onInvestmentCustomRangeSelected(startDate: LocalDate, endDate: LocalDate) {
        selectedInvestmentTimeRange.value = DashboardTimeRange(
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
    investmentRange: DashboardTimeRange,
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
        investmentRangeOption = investmentRange.option,
        investmentCustomStartDate = investmentRange.customStartDate,
        investmentCustomEndDate = investmentRange.customEndDate,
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
