package com.nicenote.presentation.dashboard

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
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nicenote.domain.model.Account
import com.nicenote.domain.model.AccountType
import com.nicenote.presentation.theme.NiceNoteTheme
import com.nicenote.presentation.util.formatCents

@Composable
fun DashboardRoute(
    onAccountClick: (String) -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    DashboardScreen(uiState = uiState, onAccountClick = onAccountClick)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onAccountClick: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(title = { Text(text = "账户透视") })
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
                    text = "加载中…",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            DashboardContent(
                uiState = uiState,
                onAccountClick = onAccountClick,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        }
    }
}

@Composable
private fun DashboardContent(
    uiState: DashboardUiState,
    onAccountClick: (String) -> Unit,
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
            DebtSummaryCards(debtSummary = uiState.debtSummary)
        }
        item(key = "monthly-summary") {
            MonthlySummaryCard(uiState = uiState)
        }
        item(key = "category-expenses") {
            CategoryExpenseCard(categoryExpenses = uiState.categoryExpenses)
        }
        item(key = "accounts-title") {
            Text(
                text = "账户",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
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
                text = "总资产",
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
                    label = "总负债",
                    amountCents = uiState.totalLiabilitiesCents,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = "净资产",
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
 * 债务汇总卡片（FR-06）：应收款（别人欠我）与应还款（我欠别人）。
 * 金额为未结清余额合计，只统计 OPEN 债务。
 */
@Composable
private fun DebtSummaryCards(debtSummary: DebtSummaryUiState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DebtCard(
            title = "应收款",
            subtitle = "别人欠我",
            amountCents = debtSummary.receivableCents,
            count = debtSummary.receivableCount,
            amountColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        DebtCard(
            title = "应还款",
            subtitle = "我欠别人",
            amountCents = debtSummary.payableCents,
            count = debtSummary.payableCount,
            amountColor = MaterialTheme.colorScheme.error,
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
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
            )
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
                text = "$count 笔未结清",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MonthlySummaryCard(uiState: DashboardUiState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "本月收支",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = uiState.monthLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryMetric(
                    label = "收入",
                    amountCents = uiState.monthlySummary.incomeCents,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = "支出",
                    amountCents = uiState.monthlySummary.expenseCents,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = "结余",
                    amountCents = uiState.monthlySummary.balanceCents,
                    color = if (uiState.monthlySummary.balanceCents < 0) {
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

@Composable
private fun CategoryExpenseCard(categoryExpenses: List<CategoryExpenseUiState>) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "本月支出分类",
                style = MaterialTheme.typography.titleMedium,
            )
            if (categoryExpenses.isEmpty()) {
                Text(
                    text = "本月暂无支出",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            } else {
                categoryExpenses.forEachIndexed { index, item ->
                    Spacer(modifier = Modifier.height(if (index == 0) 16.dp else 14.dp))
                    CategoryExpenseRow(item = item)
                }
            }
        }
    }
}

@Composable
private fun CategoryExpenseRow(item: CategoryExpenseUiState) {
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
                        "欠款合计 ${formatCents(group.totalCents)}"
                    } else {
                        "合计 ${formatCents(group.totalCents)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            group.accounts.forEach { account ->
                HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
                AccountRow(
                    account = account,
                    investmentFlow = group.investmentFlows[account.id],
                    onClick = { onAccountClick(account.id) },
                )
            }
        }
    }
}

@Composable
private fun AccountRow(
    account: Account,
    investmentFlow: InvestmentFlowUiState? = null,
    onClick: () -> Unit = {},
) {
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
                account.type == AccountType.CREDIT ->
                    "剩余额度 ${formatCents(remainingCreditCents(account))}"

                account.type == AccountType.INVESTMENT ->
                    "本月买入：${formatCents(investmentFlow?.buyCents ?: 0L)} · " +
                        "本月卖出：${formatCents(investmentFlow?.sellCents ?: 0L)}"

                else -> null
            }
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!account.enabled) {
                Text(
                    text = "已停用",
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
                    text = "欠款",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            imageVector = Icons.Filled.KeyboardArrowRight,
            contentDescription = "查看账户详情",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyAccountsCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "暂无账户",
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
                monthLabel = "2026年12月",
                monthlySummary = MonthlySummaryUiState(
                    incomeCents = 30_000_00L,
                    expenseCents = 4_250_00L,
                    balanceCents = 25_750_00L,
                ),
                categoryExpenses = listOf(
                    CategoryExpenseUiState(
                        subCategoryId = "food",
                        label = "饮食",
                        amountCents = 2_500_00L,
                        percent = 59,
                    ),
                    CategoryExpenseUiState(
                        subCategoryId = "transport",
                        label = "交通",
                        amountCents = 1_275_00L,
                        percent = 30,
                    ),
                    CategoryExpenseUiState(
                        subCategoryId = "shopping",
                        label = "购物",
                        amountCents = 475_00L,
                        percent = 11,
                    ),
                ),
                accountGroups = listOf(
                    AccountGroupUiState(
                        type = AccountType.BANK_DEBIT,
                        title = "借记卡",
                        accounts = listOf(
                            Account(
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
                        ),
                        totalCents = 35_678_90L,
                    ),
                    AccountGroupUiState(
                        type = AccountType.CREDIT,
                        title = "信用卡",
                        accounts = listOf(
                            Account(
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
                        ),
                        totalCents = 1_280_00L,
                    ),
                    AccountGroupUiState(
                        type = AccountType.INVESTMENT,
                        title = "投资",
                        accounts = listOf(
                            Account(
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
                        ),
                        totalCents = 8_000_00L,
                        investmentFlows = mapOf(
                            "3" to InvestmentFlowUiState(
                                buyCents = 5_000_00L,
                                sellCents = 1_500_00L,
                            ),
                        ),
                    ),
                ),
            ),
        )
    }
}
