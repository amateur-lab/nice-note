package lab.amateur.note.presentation.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import lab.amateur.note.R
import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.DashboardRangeOption
import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.util.TimeUtils
import lab.amateur.note.presentation.account.AddAccountDialog
import lab.amateur.note.presentation.account.AddAccountViewModel
import lab.amateur.note.presentation.components.DateRangePickerHeadline
import lab.amateur.note.presentation.theme.NiceNoteTheme
import lab.amateur.note.presentation.util.formatCents
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun DashboardRoute(
    onAccountClick: (String) -> Unit = {},
    onDebtSummaryClick: (DebtDirection) -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel(),
    addAccountViewModel: AddAccountViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val addAccountUiState by addAccountViewModel.uiState.collectAsStateWithLifecycle()
    DashboardScreen(
        uiState = uiState,
        onAccountClick = onAccountClick,
        onDebtSummaryClick = onDebtSummaryClick,
        onAddAccountClick = addAccountViewModel::onAddAccountClick,
        onRangeOptionSelected = viewModel::onRangeOptionSelected,
        onCustomRangeSelected = viewModel::onCustomRangeSelected,
        onInvestmentRangeOptionSelected = viewModel::onInvestmentRangeOptionSelected,
        onInvestmentCustomRangeSelected = viewModel::onInvestmentCustomRangeSelected,
    )

    if (addAccountUiState.isVisible) {
        AddAccountDialog(
            errorMessage = addAccountUiState.errorMessage,
            isSaving = addAccountUiState.isSaving,
            onDismiss = addAccountViewModel::onDismiss,
            onConfirm = addAccountViewModel::addAccount,
        )
    }
}

/** 自定义日期区间选择器当前服务的卡片：收支/分类或投资透视。 */
private enum class DashboardRangeTarget {
    EXPENSE,
    INVESTMENT,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onAccountClick: (String) -> Unit = {},
    onDebtSummaryClick: (DebtDirection) -> Unit = {},
    onAddAccountClick: () -> Unit = {},
    onRangeOptionSelected: (DashboardRangeOption) -> Unit = {},
    onCustomRangeSelected: (LocalDate, LocalDate) -> Unit = { _, _ -> },
    onInvestmentRangeOptionSelected: (DashboardRangeOption) -> Unit = {},
    onInvestmentCustomRangeSelected: (LocalDate, LocalDate) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    var dateRangePickerTarget by rememberSaveable {
        mutableStateOf<DashboardRangeTarget?>(null)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(title = { Text(text = stringResource(R.string.dashboard_title)) })
        },
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.common_loading),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            DashboardContent(
                uiState = uiState,
                onAccountClick = onAccountClick,
                onDebtSummaryClick = onDebtSummaryClick,
                onAddAccountClick = onAddAccountClick,
                onRangeOptionSelected = onRangeOptionSelected,
                onCustomRangeClick = {
                    dateRangePickerTarget = DashboardRangeTarget.EXPENSE
                },
                onInvestmentRangeOptionSelected = onInvestmentRangeOptionSelected,
                onInvestmentCustomRangeClick = {
                    dateRangePickerTarget = DashboardRangeTarget.INVESTMENT
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        }
    }

    val pickerTarget = dateRangePickerTarget
    if (pickerTarget != null) {
        val (initialStartDate, initialEndDate) = when (pickerTarget) {
            DashboardRangeTarget.EXPENSE ->
                uiState.customStartDate to uiState.customEndDate

            DashboardRangeTarget.INVESTMENT ->
                uiState.investmentCustomStartDate to uiState.investmentCustomEndDate
        }
        DashboardDateRangePickerDialog(
            initialStartDate = initialStartDate,
            initialEndDate = initialEndDate,
            onDismiss = { dateRangePickerTarget = null },
            onConfirm = { startDate, endDate ->
                dateRangePickerTarget = null
                when (pickerTarget) {
                    DashboardRangeTarget.EXPENSE ->
                        onCustomRangeSelected(startDate, endDate)

                    DashboardRangeTarget.INVESTMENT ->
                        onInvestmentCustomRangeSelected(startDate, endDate)
                }
            },
        )
    }
}

@Composable
private fun DashboardContent(
    uiState: DashboardUiState,
    onAccountClick: (String) -> Unit,
    onDebtSummaryClick: (DebtDirection) -> Unit,
    onAddAccountClick: () -> Unit,
    onRangeOptionSelected: (DashboardRangeOption) -> Unit,
    onCustomRangeClick: () -> Unit,
    onInvestmentRangeOptionSelected: (DashboardRangeOption) -> Unit,
    onInvestmentCustomRangeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "asset-summary") {
            AssetSummaryCard(uiState = uiState)
        }
        item(key = "debt-summary") {
            DebtSummaryCards(
                debtSummary = uiState.debtSummary,
                onDebtClick = onDebtSummaryClick,
            )
        }
        item(key = "period-summary") {
            PeriodSummaryCard(
                uiState = uiState,
                onRangeOptionSelected = onRangeOptionSelected,
                onCustomRangeClick = onCustomRangeClick,
            )
        }
        item(key = "category-breakdown") {
            CategoryBreakdownCard(
                expenseCategories = uiState.expenseCategories,
                incomeCategories = uiState.incomeCategories,
                rangeLabel = uiState.rangeOption.label,
            )
        }
        item(key = "investment-overview") {
            InvestmentOverviewCard(
                summary = uiState.investmentSummary,
                rangeOption = uiState.investmentRangeOption,
                onRangeOptionSelected = onInvestmentRangeOptionSelected,
                onCustomRangeClick = onInvestmentCustomRangeClick,
            )
        }
        item(key = "accounts-title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.dashboard_accounts),
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(onClick = onAddAccountClick) {
                    Text(text = stringResource(R.string.dashboard_add_account))
                }
            }
        }
        if (uiState.accountGroups.isEmpty()) {
            item(key = "accounts-empty") {
                EmptyAccountsCard()
            }
        } else {
            items(
                items = uiState.accountGroups,
                key = { group -> "group-${group.type}" },
            ) { group ->
                AccountGroupCard(
                    group = group,
                    onAccountClick = onAccountClick,
                )
            }
        }
    }
}

@Composable
private fun AssetSummaryCard(uiState: DashboardUiState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.dashboard_total_assets),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatCents(uiState.totalAssetsCents),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryMetric(
                    label = stringResource(R.string.dashboard_total_liabilities),
                    amountCents = uiState.totalLiabilitiesCents,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = stringResource(R.string.dashboard_net_assets),
                    amountCents = uiState.netAssetsCents,
                    color = if (uiState.netAssetsCents < 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 债务汇总卡片（FR-06.3）：应收款（别人欠我）与应还款（我欠别人）合计。
 * 金额为未结清余额合计，只统计 OPEN 债务；始终为当前快照。
 * 点击进入债务明细，并直接落在对应方向 Tab。
 */
@Composable
private fun DebtSummaryCards(
    debtSummary: DebtSummaryUiState,
    onDebtClick: (DebtDirection) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DebtCard(
            title = stringResource(R.string.debt_receivable),
            subtitle = stringResource(R.string.debt_receivable_hint),
            amountCents = debtSummary.receivableCents,
            count = debtSummary.receivableCount,
            amountColor = MaterialTheme.colorScheme.primary,
            onClick = { onDebtClick(DebtDirection.LEND) },
            modifier = Modifier.weight(1f),
        )
        DebtCard(
            title = stringResource(R.string.debt_payable),
            subtitle = stringResource(R.string.debt_payable_hint),
            amountCents = debtSummary.payableCents,
            count = debtSummary.payableCount,
            amountColor = MaterialTheme.colorScheme.error,
            onClick = { onDebtClick(DebtDirection.BORROW) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun DebtCard(
    title: String,
    subtitle: String,
    amountCents: Long,
    count: Int,
    amountColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 与 NetAssetsCard/账户行保持同一套点击实现：Card 内可点击区域由
    // Modifier.clickable 提供，避免不同 Material3 版本对 Card(onClick) 重载的差异。
    Card(modifier = modifier.clickable(onClick = onClick)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.dashboard_view_debt_desc),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = formatCents(amountCents),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = amountColor,
            )
            Text(
                text = stringResource(R.string.debt_unsettled_count, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PeriodSummaryCard(
    uiState: DashboardUiState,
    onRangeOptionSelected: (DashboardRangeOption) -> Unit,
    onCustomRangeClick: () -> Unit,
) {
    val rangeLabel = uiState.rangeOption.label
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.dashboard_period_title, rangeLabel),
                    style = MaterialTheme.typography.titleMedium,
                )
                RangeSelector(
                    selectedOption = uiState.rangeOption,
                    onOptionSelected = onRangeOptionSelected,
                    onCustomClick = onCustomRangeClick,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryMetric(
                    label = stringResource(R.string.dashboard_income),
                    amountCents = uiState.periodSummary.incomeCents,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = stringResource(R.string.dashboard_expense),
                    amountCents = uiState.periodSummary.expenseCents,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = stringResource(R.string.dashboard_balance),
                    amountCents = uiState.periodSummary.balanceCents,
                    color = if (uiState.periodSummary.balanceCents < 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 时间筛选入口：收支卡与投资卡各自复用，分别驱动两个相互独立的统计区间。
 */
@Composable
private fun RangeSelector(
    selectedOption: DashboardRangeOption,
    onOptionSelected: (DashboardRangeOption) -> Unit,
    onCustomClick: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        Text(
            text = "${selectedOption.label} ▼",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clickable { expanded = true }
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DashboardRangeOption.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(text = option.label) },
                    onClick = {
                        expanded = false
                        if (option == DashboardRangeOption.CUSTOM) {
                            onCustomClick()
                        } else {
                            onOptionSelected(option)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    amountCents: Long,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = formatCents(amountCents),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = color,
        )
    }
}

private enum class CategoryTab(val label: String) {
    EXPENSE("支出"),
    INCOME("收入"),
}

/**
 * 分类占比卡片：支出/收入 Tab 共用当前统计区间，切换 Tab 不重新查询。
 * 数据侧由同一 selectedTimeRange 驱动，两个 Tab 始终同步。
 */
@Composable
private fun CategoryBreakdownCard(
    expenseCategories: List<CategoryShareUiState>,
    incomeCategories: List<CategoryShareUiState>,
    rangeLabel: String,
) {
    var selectedTab by rememberSaveable { mutableStateOf(CategoryTab.EXPENSE) }
    val items = when (selectedTab) {
        CategoryTab.EXPENSE -> expenseCategories
        CategoryTab.INCOME -> incomeCategories
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.dashboard_category_title, rangeLabel),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = { Text(text = tab.label) },
                    )
                }
            }
            if (items.isEmpty()) {
                Text(
                    text = if (selectedTab == CategoryTab.EXPENSE) {
                        stringResource(R.string.dashboard_no_expense)
                    } else {
                        stringResource(R.string.dashboard_no_income)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            } else {
                items.forEachIndexed { index, item ->
                    Spacer(modifier = Modifier.height(if (index == 0) 16.dp else 14.dp))
                    CategoryShareRow(item = item)
                }
            }
        }
    }
}

@Composable
private fun CategoryShareRow(item: CategoryShareUiState) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = formatCents(item.amountCents),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LinearProgressIndicator(
                progress = { item.percent / 100f },
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "${item.percent}%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 全局投资透视：总投资资产为所有投资账户当前余额之和（快照）；
 * 资金面转入/转出与交易面买入/卖出使用卡片右上角独立选择的时间范围，
 * 与收支统计区间互不影响。
 */
@Composable
private fun InvestmentOverviewCard(
    summary: InvestmentSummaryUiState,
    rangeOption: DashboardRangeOption,
    onRangeOptionSelected: (DashboardRangeOption) -> Unit,
    onCustomRangeClick: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.dashboard_investment_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                RangeSelector(
                    selectedOption = rangeOption,
                    onOptionSelected = onRangeOptionSelected,
                    onCustomClick = onCustomRangeClick,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.dashboard_investment_total),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatCents(summary.totalBalanceCents),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(
                    R.string.dashboard_transfer_in_out,
                    formatCents(summary.transferInCents),
                    formatCents(summary.transferOutCents),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.dashboard_trade_buy_sell,
                    formatCents(summary.buyCents),
                    formatCents(summary.sellCents),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AccountGroupCard(
    group: AccountGroupUiState,
    onAccountClick: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = if (group.type == AccountType.CREDIT) {
                        stringResource(
                            R.string.dashboard_debt_total,
                            formatCents(group.totalCents),
                        )
                    } else {
                        stringResource(
                            R.string.dashboard_asset_total,
                            formatCents(group.totalCents),
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            group.accounts.forEach { item ->
                HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
                AccountRow(
                    item = item,
                    onClick = { onAccountClick(item.account.id) },
                )
            }
        }
    }
}

@Composable
private fun AccountRow(
    item: DashboardAccountUiState,
    onClick: () -> Unit = {},
) {
    val account = item.account
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = account.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (account.enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            val supportingText = when {
                account.type == AccountType.CREDIT -> stringResource(
                    R.string.dashboard_remaining_credit,
                    formatCents(remainingCreditCents(account)),
                )

                else -> null
            }
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // FR-06.2：账户列表展示最近一笔分录时间；无流水时明确标注。
            val lastEntryAtEpoch = item.lastEntryAtEpoch
            Text(
                text = if (lastEntryAtEpoch != null) {
                    stringResource(
                        R.string.dashboard_last_entry,
                        TimeUtils.formatDateTimeForDisplay(lastEntryAtEpoch),
                    )
                } else {
                    stringResource(R.string.common_no_entries)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!account.enabled) {
                Text(
                    text = stringResource(R.string.common_disabled),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatCents(account.balanceCents),
                style = MaterialTheme.typography.titleSmall,
            )
            if (account.type == AccountType.CREDIT) {
                Text(
                    text = stringResource(R.string.dashboard_debt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = stringResource(R.string.dashboard_view_account_desc),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyAccountsCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.dashboard_empty_accounts),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp),
        )
    }
}

/**
 * 信用卡剩余额度 = 额度 − 当前欠款；不落库，仅在展示层推导（BR-03）。
 */
private fun remainingCreditCents(account: Account): Long =
    (account.creditLimitCents ?: 0L) - account.balanceCents

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardDateRangePickerDialog(
    initialStartDate: LocalDate?,
    initialEndDate: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate) -> Unit,
) {
    val today = LocalDate.now()
    val dateRangePickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = (initialStartDate ?: today.withDayOfMonth(1))
            .toUtcStartOfDayMillis(),
        initialSelectedEndDateMillis = (initialEndDate ?: today)
            .toUtcStartOfDayMillis(),
    )
    val startMillis = dateRangePickerState.selectedStartDateMillis
    val endMillis = dateRangePickerState.selectedEndDateMillis

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    if (startMillis != null && endMillis != null) {
                        onConfirm(startMillis.toUtcLocalDate(), endMillis.toUtcLocalDate())
                    }
                },
                enabled = startMillis != null && endMillis != null,
            ) {
                Text(text = stringResource(R.string.common_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.common_cancel))
            }
        },
    ) {
        DateRangePicker(
            state = dateRangePickerState,
            modifier = Modifier.weight(1f),
            // 第一行（原生月份下拉）留空；第二行 headline 用自定义可点击日期替换。
            title = {},
            headline = {
                DateRangePickerHeadline(
                    startDateMillis = dateRangePickerState.selectedStartDateMillis,
                    endDateMillis = dateRangePickerState.selectedEndDateMillis,
                    displayedMonthMillis = dateRangePickerState.displayedMonthMillis,
                    yearRange = dateRangePickerState.yearRange,
                    onDisplayedMonthChange = { monthStartUtcMillis ->
                        // 仅改变日历展示月份，已选 start/end 保持不变。
                        dateRangePickerState.displayedMonthMillis = monthStartUtcMillis
                    },
                    modifier = Modifier.padding(
                        start = 24.dp,
                        top = 16.dp,
                        end = 24.dp,
                        bottom = 12.dp,
                    ),
                )
            },
            showModeToggle = false,
        )
    }
}

// Material3 DatePicker 以 UTC 零点毫秒表示日期，与本地区间的转换在此显式处理。
private fun LocalDate.toUtcStartOfDayMillis(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Preview(showBackground = true, widthDp = 400, heightDp = 900)
@Composable
private fun DashboardScreenPreview() {
    NiceNoteTheme {
        DashboardScreen(
            uiState = DashboardUiState(
                isLoading = false,
                totalAssetsCents = 45_678_90L,
                totalLiabilitiesCents = 1_380_00L,
                netAssetsCents = 44_298_90L,
                debtSummary = DebtSummaryUiState(
                    receivableCents = 600_00L,
                    payableCents = 100_00L,
                    receivableCount = 2,
                    payableCount = 1,
                ),
                periodSummary = PeriodSummaryUiState(
                    incomeCents = 30_000_00L,
                    expenseCents = 4_250_00L,
                    balanceCents = 25_750_00L,
                ),
                expenseCategories = listOf(
                    CategoryShareUiState(
                        subCategoryId = "food",
                        label = "饮食",
                        amountCents = 2_500_00L,
                        percent = 59,
                    ),
                    CategoryShareUiState(
                        subCategoryId = "transport",
                        label = "交通",
                        amountCents = 1_275_00L,
                        percent = 30,
                    ),
                    CategoryShareUiState(
                        subCategoryId = "shopping",
                        label = "购物",
                        amountCents = 475_00L,
                        percent = 11,
                    ),
                ),
                incomeCategories = listOf(
                    CategoryShareUiState(
                        subCategoryId = "salary",
                        label = "工资",
                        amountCents = 24_000_00L,
                        percent = 80,
                    ),
                    CategoryShareUiState(
                        subCategoryId = "bonus",
                        label = "奖金",
                        amountCents = 6_000_00L,
                        percent = 20,
                    ),
                ),
                investmentSummary = InvestmentSummaryUiState(
                    totalBalanceCents = 8_000_00L,
                    buyCents = 5_000_00L,
                    sellCents = 1_500_00L,
                    transferInCents = 10_000_00L,
                    transferOutCents = 2_000_00L,
                ),
                accountGroups = listOf(
                    AccountGroupUiState(
                        type = AccountType.BANK_DEBIT,
                        title = "借记卡",
                        accounts = listOf(
                            DashboardAccountUiState(
                                account = Account(
                                    id = "1",
                                    type = AccountType.BANK_DEBIT,
                                    name = "招商银行借记卡",
                                    balanceCents = 35_678_90L,
                                    creditLimitCents = null,
                                    billingDay = null,
                                    dueDay = null,
                                    enabled = true,
                                    createdAt = 0L,
                                ),
                                lastEntryAtEpoch = System.currentTimeMillis(),
                            ),
                        ),
                        totalCents = 35_678_90L,
                    ),
                    AccountGroupUiState(
                        type = AccountType.CREDIT,
                        title = "信用卡",
                        accounts = listOf(
                            DashboardAccountUiState(
                                account = Account(
                                    id = "2",
                                    type = AccountType.CREDIT,
                                    name = "银行信用卡",
                                    balanceCents = 1_280_00L,
                                    creditLimitCents = 5_000_00L,
                                    billingDay = 5,
                                    dueDay = 20,
                                    enabled = true,
                                    createdAt = 1L,
                                ),
                                lastEntryAtEpoch = System.currentTimeMillis(),
                            ),
                        ),
                        totalCents = 1_280_00L,
                    ),
                    AccountGroupUiState(
                        type = AccountType.INVESTMENT,
                        title = "投资",
                        accounts = listOf(
                            DashboardAccountUiState(
                                account = Account(
                                    id = "3",
                                    type = AccountType.INVESTMENT,
                                    name = "股票账户",
                                    balanceCents = 8_000_00L,
                                    creditLimitCents = null,
                                    billingDay = null,
                                    dueDay = null,
                                    enabled = true,
                                    createdAt = 2L,
                                ),
                                lastEntryAtEpoch = null,
                            ),
                        ),
                        totalCents = 8_000_00L,
                    ),
                ),
            ),
        )
    }
}
