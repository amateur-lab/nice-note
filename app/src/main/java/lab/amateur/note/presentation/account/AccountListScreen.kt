package lab.amateur.note.presentation.account

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import lab.amateur.note.R
import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.RecentRecord
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.TradeSide
import lab.amateur.note.presentation.record.RecordEditDialog
import lab.amateur.note.presentation.theme.NiceNoteTheme
import lab.amateur.note.presentation.util.displayName
import lab.amateur.note.presentation.util.formatCents
import lab.amateur.note.presentation.util.ledgerAmountColor
import lab.amateur.note.presentation.util.signedAmountText
import kotlinx.coroutines.flow.flowOf

@Composable
fun AccountListRoute(
    onNetAssetsClick: () -> Unit = {},
    onManageAccountsClick: () -> Unit = {},
    onManageCategoriesClick: () -> Unit = {},
    viewModel: AccountListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentRecords = viewModel.recentRecords.collectAsLazyPagingItems()
    var isRecordDialogVisible by rememberSaveable { mutableStateOf(false) }
    // null 表示新增；非 null 表示编辑对应交易组
    var editingGroupId by rememberSaveable { mutableStateOf<String?>(null) }

    AccountListScreen(
        uiState = uiState,
        recentRecords = recentRecords,
        onCreateRecordClick = {
            editingGroupId = null
            isRecordDialogVisible = true
        },
        onRecordItemClick = { groupId ->
            editingGroupId = groupId
            isRecordDialogVisible = true
        },
        onNetAssetsClick = onNetAssetsClick,
        onManageAccountsClick = onManageAccountsClick,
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
    recentRecords: LazyPagingItems<RecentRecord>,
    onCreateRecordClick: () -> Unit = {},
    onRecordItemClick: (String) -> Unit = {},
    onNetAssetsClick: () -> Unit = {},
    onManageAccountsClick: () -> Unit = {},
    onManageCategoriesClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var menuExpanded by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.ic_brand_logo),
                            contentDescription = null,
                            modifier = Modifier.size(30.dp),
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                        Text(text = "NiceNote")
                    }
                },
                actions = {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.common_more),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(text = stringResource(R.string.account_manage)) },
                            onClick = {
                                menuExpanded = false
                                onManageAccountsClick()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(text = stringResource(R.string.category_manage)) },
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
            FloatingActionButton(onClick = onCreateRecordClick) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.record_add),
                )
            }
        },
    ) { innerPadding ->
        if (uiState.isLoading) {
            CenteredHint(
                text = stringResource(R.string.common_loading),
                modifier = Modifier.padding(innerPadding),
            )
        } else {
            RecentRecordList(
                uiState = uiState,
                recentRecords = recentRecords,
                onNetAssetsClick = onNetAssetsClick,
                onRecordItemClick = onRecordItemClick,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }

}

@Composable
private fun RecentRecordList(
    uiState: AccountListUiState,
    recentRecords: LazyPagingItems<RecentRecord>,
    onNetAssetsClick: () -> Unit,
    onRecordItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 读取 LazyPagingItems 快照状态：翻页或数据失效时 Compose 自动重组。
    // distinctBy(id) 兜底：交易组 id 唯一，避免翻页瞬间的重复项造成 LazyColumn key 冲突。
    val loadedRecords = (0 until recentRecords.itemCount)
        .mapNotNull { index -> recentRecords[index] }
        .distinctBy { it.id }
    val groups = groupRecentRecordsByDate(loadedRecords)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        // 底部留白 88dp，保证 FAB 不遮挡最后一条流水。
        contentPadding = PaddingValues(bottom = 88.dp),
    ) {
        item(key = "net-assets-card") {
            NetAssetsCard(
                netAssetsCents = uiState.netAssetsCents,
                onClick = onNetAssetsClick,
            )
        }
        item(key = "recent-records-header") {
            SectionHeader(text = stringResource(R.string.account_recent_records))
        }

        when {
            recentRecords.loadState.refresh is LoadState.Loading &&
                recentRecords.itemCount == 0 -> {
                item(key = "recent-records-loading") {
                    PagingLoadingFooter()
                }
            }

            recentRecords.loadState.refresh is LoadState.Error &&
                recentRecords.itemCount == 0 -> {
                item(key = "recent-records-error") {
                    PagingErrorFooter(onRetry = recentRecords::retry)
                }
            }

            recentRecords.itemCount == 0 -> {
                item(key = "recent-records-empty") {
                    EmptyRecentRecordsHint(hasAccounts = uiState.hasAccounts)
                }
            }

            else -> {
                groups.forEach { group ->
                    item(key = "record-date-${group.date}") {
                        DateGroupHeader(text = group.label)
                    }
                    items(items = group.records, key = { "record-${it.id}" }) { record ->
                        RecentRecordRow(
                            record = record,
                            subCategoryNames = uiState.subCategoryNames,
                            onClick = { onRecordItemClick(record.id) },
                        )
                        HorizontalDivider()
                    }
                }

                when (val append = recentRecords.loadState.append) {
                    is LoadState.Loading -> {
                        item(key = "recent-records-append-loading") {
                            PagingLoadingFooter()
                        }
                    }

                    is LoadState.Error -> {
                        item(key = "recent-records-append-error") {
                            PagingErrorFooter(onRetry = recentRecords::retry)
                        }
                    }

                    // 没有更多数据时 PagingSource 返回 null nextKey，不再发起请求。
                    is LoadState.NotLoading -> Unit
                }
            }
        }
    }
}

/**
 * 全局资产卡片：横跨屏幕的大字净资产。点击直接切换到“账户透视”Tab。
 */
@Composable
private fun NetAssetsCard(
    netAssetsCents: Long,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        R.string.account_net_assets,
                        formatCents(netAssetsCents),
                    ),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (netAssetsCents < 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.account_view_overview),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.account_view_overview_desc),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
            record.tradeSide == TradeSide.BUY -> stringResource(R.string.account_invest_buy)

        record.semanticType == SemanticType.INVEST_TRADE &&
            record.tradeSide == TradeSide.SELL -> stringResource(R.string.account_invest_sell)

        else -> record.semanticType.displayName()
    }
    val isIncrease = record.amountIncreaseOrNull()
    val amountText = if (isIncrease == null) {
        formatCents(record.amountCents)
    } else {
        signedAmountText(record.amountCents, isIncrease)
    }
    val amountColor = if (isIncrease == null) {
        Color.Unspecified
    } else {
        ledgerAmountColor(isIncrease)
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

/**
 * 主界面流水按语义类型统一资金方向：
 * 收入/借入/收款/退款为流入（+、绿色），支出/借出/还款/信用卡还款为流出（-、红色）。
 * 转账、投资划转、余额调整在组内可能同时影响多个账户，保持中性不强行加符号。
 */
private fun RecentRecord.amountIncreaseOrNull(): Boolean? = when {
    tradeSide == TradeSide.BUY -> false
    tradeSide == TradeSide.SELL -> true
    semanticType == SemanticType.INCOME -> true
    semanticType == SemanticType.DEBT_BORROW -> true
    semanticType == SemanticType.DEBT_RECEIVE -> true
    semanticType == SemanticType.REFUND -> true
    semanticType == SemanticType.EXPENSE -> false
    semanticType == SemanticType.DEBT_LEND -> false
    semanticType == SemanticType.DEBT_REPAY -> false
    semanticType == SemanticType.CREDIT_CARD_REPAY -> false
    else -> null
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
private fun EmptyRecentRecordsHint(hasAccounts: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (hasAccounts) {
                stringResource(R.string.account_empty_with_accounts)
            } else {
                stringResource(R.string.account_empty_without_accounts)
            },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PagingLoadingFooter() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(24.dp),
            strokeWidth = 2.dp,
        )
    }
}

@Composable
private fun PagingErrorFooter(onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        TextButton(onClick = onRetry) {
            Text(text = stringResource(R.string.common_retry))
        }
    }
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

private fun previewRecentRecords(): List<RecentRecord> = listOf(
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
)

@Preview(showBackground = true, widthDp = 400, heightDp = 720)
@Composable
private fun AccountListScreenPreview() {
    val recordsFlow = remember { flowOf(PagingData.from(previewRecentRecords())) }
    val records = recordsFlow.collectAsLazyPagingItems()
    NiceNoteTheme {
        AccountListScreen(
            uiState = AccountListUiState(
                netAssetsCents = 44_298_90L,
                hasAccounts = true,
                subCategoryNames = mapOf("food" to "饮食"),
                isLoading = false,
            ),
            recentRecords = records,
        )
    }
}

@Preview(showBackground = true, widthDp = 400, heightDp = 720)
@Composable
private fun AccountListScreenEmptyPreview() {
    val recordsFlow = remember { flowOf(PagingData.from(emptyList<RecentRecord>())) }
    val records = recordsFlow.collectAsLazyPagingItems()
    NiceNoteTheme {
        AccountListScreen(
            uiState = AccountListUiState(
                netAssetsCents = 0L,
                hasAccounts = false,
                isLoading = false,
            ),
            recentRecords = records,
        )
    }
}
