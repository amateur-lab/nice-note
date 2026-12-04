package com.nicenote.presentation.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nicenote.domain.model.Account
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.Category
import com.nicenote.domain.model.RecentRecord
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TradeSide
import com.nicenote.presentation.record.RecordEditDialog
import com.nicenote.presentation.theme.NiceNoteTheme
import com.nicenote.presentation.util.displayName
import com.nicenote.presentation.util.formatCents

@Composable
fun AccountListRoute(
    onAccountClick: (String) -> Unit = {},
    onManageCategoriesClick: () -> Unit = {},
    viewModel: AccountListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isRecordDialogVisible by rememberSaveable { mutableStateOf(false) }
    // null 表示新增；非 null 表示编辑对应交易组
    var editingGroupId by rememberSaveable { mutableStateOf<String?>(null) }

    AccountListScreen(
        uiState = uiState,
        onAddAccountClick = viewModel::onAddAccountClick,
        onDismissAddDialog = viewModel::onAddAccountDismiss,
        onConfirmAddAccount = viewModel::addAccount,
        onCreateRecordClick = {
            editingGroupId = null
            isRecordDialogVisible = true
        },
        onRecordItemClick = { groupId ->
            editingGroupId = groupId
            isRecordDialogVisible = true
        },
        onAccountClick = onAccountClick,
        onManageCategoriesClick = onManageCategoriesClick,
    )

    if (isRecordDialogVisible) {
        RecordEditDialog(
            groupId = editingGroupId,
            onDismiss = {
                isRecordDialogVisible = false
                editingGroupId = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountListScreen(
    uiState: AccountListUiState,
    onAddAccountClick: () -> Unit = {},
    onDismissAddDialog: () -> Unit = {},
    onConfirmAddAccount: (String, Long, AccountType, Long?, Int?, Int?) -> Unit =
        { _, _, _, _, _, _ -> },
    onCreateRecordClick: () -> Unit = {},
    onRecordItemClick: (String) -> Unit = {},
    onAccountClick: (String) -> Unit = {},
    onManageCategoriesClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var menuExpanded by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = "NiceNote") },
                actions = {
                    TextButton(onClick = onCreateRecordClick) {
                        Text(text = "记一笔")
                    }
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "更多",
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(text = "分类管理") },
                            onClick = {
                                menuExpanded = false
                                onManageCategoriesClick()
                            },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddAccountClick) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "新增账户",
                )
            }
        },
    ) { innerPadding ->
        when {
            uiState.isLoading -> CenteredHint(
                text = "加载中…",
                modifier = Modifier.padding(innerPadding),
            )
            uiState.accounts.isEmpty() && uiState.recentRecords.isEmpty() -> CenteredHint(
                text = "暂无账户，点击右下角 + 新增",
                modifier = Modifier.padding(innerPadding),
            )
            else -> AccountList(
                accounts = uiState.accounts,
                recentRecords = uiState.recentRecords,
                subCategoryNames = uiState.subCategoryNames,
                onAccountClick = onAccountClick,
                onRecordItemClick = onRecordItemClick,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }

    if (uiState.isAddDialogVisible) {
        AddAccountDialog(
            errorMessage = uiState.addAccountError,
            isSaving = uiState.isSaving,
            onDismiss = onDismissAddDialog,
            onConfirm = onConfirmAddAccount,
        )
    }
}

@Composable
private fun AccountList(
    accounts: List<Account>,
    recentRecords: List<RecentRecord>,
    subCategoryNames: Map<String, String>,
    onAccountClick: (String) -> Unit,
    onRecordItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        // 底部留白，避免最后一行被 FAB 遮挡
        contentPadding = PaddingValues(bottom = 88.dp),
    ) {
        items(items = accounts, key = { "account-${it.id}" }) { account ->
            AccountRow(
                account = account,
                onClick = { onAccountClick(account.id) },
            )
            HorizontalDivider()
        }
        if (recentRecords.isNotEmpty()) {
            item(key = "recent-records-header") {
                SectionHeader(text = "最近记录")
            }
            groupRecentRecordsByDate(recentRecords).forEach { group ->
                item(key = "record-date-${group.date}") {
                    DateGroupHeader(text = group.label)
                }
                items(items = group.records, key = { "record-${it.id}" }) { record ->
                    RecentRecordRow(
                        record = record,
                        subCategoryNames = subCategoryNames,
                        onClick = { onRecordItemClick(record.id) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun AccountRow(
    account: Account,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = account.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (account.enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (!account.enabled) {
                Text(
                    text = "已停用",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = formatCents(account.balanceCents),
            style = MaterialTheme.typography.titleMedium,
        )
        Icon(
            imageVector = Icons.Filled.KeyboardArrowRight,
            contentDescription = "查看账户详情",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RecentRecordRow(
    record: RecentRecord,
    subCategoryNames: Map<String, String>,
    onClick: () -> Unit,
) {
    val subtitle = buildList {
        addAll(record.accountNames)
        record.subCategoryId?.let { id -> subCategoryNames[id] }?.let { add(it) }
    }.joinToString(" · ")

    // 投资交易按分录方向呈现为买入（现金流出）/卖出（现金流入），与收支的语义保持一致。
    val title = when {
        record.semanticType == SemanticType.INVEST_TRADE &&
            record.tradeSide == TradeSide.BUY -> "投资买入"
        record.semanticType == SemanticType.INVEST_TRADE &&
            record.tradeSide == TradeSide.SELL -> "投资卖出"
        else -> record.semanticType.displayName()
    }
    val amountText = when (record.tradeSide) {
        TradeSide.BUY -> "-${formatCents(record.amountCents)}"
        TradeSide.SELL -> "+${formatCents(record.amountCents)}"
        null -> formatCents(record.amountCents)
    }
    val amountColor = when (record.tradeSide) {
        TradeSide.BUY -> MaterialTheme.colorScheme.error
        TradeSide.SELL -> Color(0xFF2E7D32)
        null -> Color.Unspecified
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (record.note.isNotBlank()) {
                Text(
                    text = record.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = amountText,
            style = MaterialTheme.typography.titleSmall,
            color = amountColor,
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp),
    )
}

@Composable
private fun DateGroupHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun CenteredHint(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true, widthDp = 400, heightDp = 720)
@Composable
private fun AccountListScreenPreview() {
    NiceNoteTheme {
        AccountListScreen(
            uiState = AccountListUiState(
                accounts = listOf(
                    Account(
                        id = "1",
                        type = AccountType.BANK_DEBIT,
                        name = "招商银行借记卡",
                        balanceCents = 12_345_67L,
                        creditLimitCents = null,
                        billingDay = null,
                        dueDay = null,
                        enabled = true,
                        createdAt = 0L,
                    ),
                    Account(
                        id = "2",
                        type = AccountType.CREDIT,
                        name = "银行信用卡",
                        balanceCents = 500_00L,
                        creditLimitCents = 5_000_00L,
                        billingDay = 5,
                        dueDay = 20,
                        enabled = true,
                        createdAt = 1L,
                    ),
                ),
                recentRecords = listOf(
                    RecentRecord(
                        id = "tg-1",
                        semanticType = SemanticType.EXPENSE,
                        category = Category.EXPENSE,
                        subCategoryId = "food",
                        note = "午饭",
                        occurredAtEpoch = System.currentTimeMillis(),
                        amountCents = 3_500L,
                        accountNames = listOf("银行信用卡"),
                    ),
                    RecentRecord(
                        id = "tg-2",
                        semanticType = SemanticType.CREDIT_CARD_REPAY,
                        category = Category.CREDIT_CARD_REPAY,
                        subCategoryId = null,
                        note = "",
                        occurredAtEpoch = System.currentTimeMillis() - 86_400_000L,
                        amountCents = 50_000L,
                        accountNames = listOf("招商银行借记卡", "银行信用卡"),
                    ),
                ),
                subCategoryNames = mapOf("food" to "饮食"),
                isLoading = false,
            ),
        )
    }
}

@Preview(showBackground = true, widthDp = 400, heightDp = 720)
@Composable
private fun AccountListScreenEmptyPreview() {
    NiceNoteTheme {
        AccountListScreen(uiState = AccountListUiState(isLoading = false))
    }
}
