package lab.amateur.note.presentation.debt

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.model.DebtItem
import lab.amateur.note.domain.model.DebtStatus
import lab.amateur.note.domain.util.TimeUtils
import lab.amateur.note.presentation.theme.NiceNoteTheme
import lab.amateur.note.presentation.util.formatCents

@Composable
fun DebtListRoute(
    onBack: () -> Unit,
    initialDirection: DebtDirection? = null,
    viewModel: DebtListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    DebtListScreen(
        uiState = uiState,
        onBack = onBack,
        initialDirection = initialDirection,
    )
}

/**
 * 债务明细（FR-06.3）：应收款、应还款合计 + 未结清明细。
 * 明细按往来对象名称、到期日排序，通过应收/应还 Tab 只展示对应方向，
 * 从账户透视的债务卡片进入时直接落在该方向 Tab。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtListScreen(
    uiState: DebtListUiState,
    onBack: () -> Unit = {},
    initialDirection: DebtDirection? = null,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.debt_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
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
            DebtListContent(
                uiState = uiState,
                initialDirection = initialDirection,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        }
    }
}

/** 债务明细方向 Tab：只渲染对应方向的未结清明细。 */
private enum class DebtTab(val label: String) {
    RECEIVABLE("应收款"),
    PAYABLE("应还款"),
}

private fun DebtDirection?.toDebtTab(): DebtTab = when (this) {
    DebtDirection.BORROW -> DebtTab.PAYABLE
    DebtDirection.LEND, null -> DebtTab.RECEIVABLE
}

@Composable
private fun DebtListContent(
    uiState: DebtListUiState,
    initialDirection: DebtDirection?,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable {
        mutableStateOf(initialDirection.toDebtTab())
    }
    val visibleDebts = when (selectedTab) {
        DebtTab.RECEIVABLE -> uiState.receivableDebts
        DebtTab.PAYABLE -> uiState.payableDebts
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "debt-totals") {
            DebtTotalsRow(
                receivableCents = uiState.receivableCents,
                payableCents = uiState.payableCents,
                receivableCount = uiState.receivableDebts.size,
                payableCount = uiState.payableDebts.size,
            )
        }
        item(key = "debt-tabs") {
            DebtDirectionTabs(
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it },
            )
        }
        item(key = "debt-section-header") {
            DebtSectionHeader(
                title = selectedTab.label,
                count = visibleDebts.size,
            )
        }
        if (visibleDebts.isEmpty()) {
            item(key = "debt-empty-${selectedTab.name}") {
                DebtEmptyHint(
                    text = stringResource(R.string.debt_empty, selectedTab.label),
                )
            }
        } else {
            items(
                items = visibleDebts,
                key = { debt -> "${selectedTab.name}-${debt.debtId}" },
            ) { debt ->
                DebtRow(debt = debt)
                HorizontalDivider(modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
    }
}

@Composable
private fun DebtDirectionTabs(
    selectedTab: DebtTab,
    onTabSelected: (DebtTab) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DebtTab.entries.forEach { tab ->
            FilterChip(
                selected = selectedTab == tab,
                onClick = { onTabSelected(tab) },
                label = { Text(text = tab.label) },
            )
        }
    }
}

@Composable
private fun DebtTotalsRow(
    receivableCents: Long,
    payableCents: Long,
    receivableCount: Int,
    payableCount: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DebtTotalCard(
            title = stringResource(R.string.debt_receivable),
            subtitle = stringResource(R.string.debt_receivable_hint),
            amountCents = receivableCents,
            count = receivableCount,
            amountColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        DebtTotalCard(
            title = stringResource(R.string.debt_payable),
            subtitle = stringResource(R.string.debt_payable_hint),
            amountCents = payableCents,
            count = payableCount,
            amountColor = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun DebtTotalCard(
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
                text = stringResource(R.string.debt_unsettled_count, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DebtSectionHeader(
    title: String,
    count: Int,
) {
    Text(
        text = stringResource(R.string.debt_section_title, title, count),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
    )
}

@Composable
private fun DebtEmptyHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
    )
}

@Composable
private fun DebtRow(debt: DebtItem) {
    val isReceivable = debt.direction == DebtDirection.LEND
    val amountColor = if (isReceivable) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }
    val dueDateEpoch = debt.dueDateEpoch
    val dueText = if (dueDateEpoch != null) {
        stringResource(
            R.string.debt_due_date,
            TimeUtils.formatDateForDisplay(dueDateEpoch),
        )
    } else {
        stringResource(R.string.debt_no_due_date)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = debt.counterpartyName,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = dueText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    R.string.debt_principal_settled,
                    formatCents(debt.principalCents),
                    formatCents(debt.settledCents),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatCents(debt.remainingCents),
                style = MaterialTheme.typography.titleSmall,
                color = amountColor,
            )
            Text(
                text = stringResource(
                    if (isReceivable) {
                        R.string.debt_receivable_short
                    } else {
                        R.string.debt_payable_short
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 400, heightDp = 720)
@Composable
private fun DebtListScreenPreview() {
    NiceNoteTheme {
        DebtListScreen(
            uiState = DebtListUiState(
                isLoading = false,
                receivableCents = 160_00L,
                payableCents = 200_00L,
                receivableDebts = listOf(
                    DebtItem(
                        debtId = "d1",
                        issueGroupId = "g1",
                        counterpartyId = "c1",
                        counterpartyName = "张三",
                        direction = DebtDirection.LEND,
                        principalCents = 100_00L,
                        settledCents = 40_00L,
                        dueDateEpoch = System.currentTimeMillis(),
                        status = DebtStatus.OPEN,
                    ),
                    DebtItem(
                        debtId = "d2",
                        issueGroupId = "g2",
                        counterpartyId = "c2",
                        counterpartyName = "李四",
                        direction = DebtDirection.LEND,
                        principalCents = 100_00L,
                        settledCents = 0L,
                        dueDateEpoch = null,
                        status = DebtStatus.OPEN,
                    ),
                ),
                payableDebts = listOf(
                    DebtItem(
                        debtId = "d3",
                        issueGroupId = "g3",
                        counterpartyId = "c3",
                        counterpartyName = "王五",
                        direction = DebtDirection.BORROW,
                        principalCents = 200_00L,
                        settledCents = 0L,
                        dueDateEpoch = System.currentTimeMillis() + 86_400_000L,
                        status = DebtStatus.OPEN,
                    ),
                ),
            ),
        )
    }
}
