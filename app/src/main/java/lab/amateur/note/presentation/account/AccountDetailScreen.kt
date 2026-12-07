package lab.amateur.note.presentation.account

import android.widget.Toast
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import lab.amateur.note.R
import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.model.AccountLedgerEntry
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.util.TimeUtils
import lab.amateur.note.presentation.theme.NiceNoteTheme
import lab.amateur.note.presentation.util.displayName
import lab.amateur.note.presentation.util.formatCents
import lab.amateur.note.presentation.util.ledgerAmountColor
import lab.amateur.note.presentation.util.signedAmountText

@Composable
fun AccountDetailRoute(
    onBack: () -> Unit,
    viewModel: AccountDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val messageRes = uiState.messageRes
    val message = if (messageRes != null) stringResource(messageRes) else null
    LaunchedEffect(messageRes) {
        if (message != null) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.consumeMessage()
        }
    }

    // 账户已物理删除：返回上一页，避免停留在“账户不存在”的空详情页。
    LaunchedEffect(uiState.isDeleted) {
        if (uiState.isDeleted) onBack()
    }

    AccountDetailScreen(
        uiState = uiState,
        onBack = onBack,
        onEditClick = viewModel::onEditClick,
        onDismissEditor = viewModel::onDismissEditor,
        onSaveAccount = viewModel::saveAccount,
        onDeleteClick = viewModel::onDeleteClick,
        onDismissDeleteDialog = viewModel::onDismissDeleteDialog,
        onConfirmDelete = viewModel::deleteAccount,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountDetailScreen(
    uiState: AccountDetailUiState,
    onBack: () -> Unit = {},
    onEditClick: () -> Unit = {},
    onDismissEditor: () -> Unit = {},
    onSaveAccount: (String, Long?, Int?, Int?, Boolean) -> Unit = { _, _, _, _, _ -> },
    onDeleteClick: () -> Unit = {},
    onDismissDeleteDialog: () -> Unit = {},
    onConfirmDelete: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val account = uiState.account

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(text = account?.name ?: stringResource(R.string.account_detail_title))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
                actions = {
                    if (account != null) {
                        TextButton(onClick = onEditClick) {
                            Text(text = stringResource(R.string.account_edit))
                        }
                        IconButton(
                            onClick = onDeleteClick,
                            enabled = !uiState.isDeleting && !uiState.deleteBlocked,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.account_delete),
                                tint = if (uiState.deleteBlocked || uiState.isDeleting) {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        when {
            uiState.isLoading -> DetailCenteredHint(
                text = stringResource(R.string.common_loading),
                modifier = Modifier.padding(innerPadding),
            )

            account == null -> DetailCenteredHint(
                text = stringResource(R.string.account_not_found),
                modifier = Modifier.padding(innerPadding),
            )

            else -> AccountDetailContent(
                account = account,
                entries = uiState.entries,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        }
    }

    if (account != null && uiState.isEditorVisible) {
        AccountEditDialog(
            account = account,
            isSaving = uiState.isSaving,
            errorMessage = uiState.errorMessage,
            onDismiss = onDismissEditor,
            onConfirm = onSaveAccount,
        )
    }

    if (account != null && uiState.isDeleteDialogVisible) {
        AlertDialog(
            onDismissRequest = { if (!uiState.isDeleting) onDismissDeleteDialog() },
            title = { Text(text = stringResource(R.string.account_delete)) },
            text = {
                Text(text = stringResource(R.string.account_delete_confirm, account.name))
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmDelete,
                    enabled = !uiState.isDeleting,
                ) {
                    Text(
                        text = if (uiState.isDeleting) {
                            stringResource(R.string.account_deleting)
                        } else {
                            stringResource(R.string.common_delete)
                        },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissDeleteDialog,
                    enabled = !uiState.isDeleting,
                ) {
                    Text(text = stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun AccountDetailContent(
    account: Account,
    entries: List<AccountLedgerEntry>,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "account-summary") {
            AccountSummaryCard(account = account)
        }
        item(key = "entries-title") {
            Text(
                text = stringResource(R.string.account_entries),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
        }
        if (entries.isEmpty()) {
            item(key = "entries-empty") {
                Text(
                    text = stringResource(R.string.common_no_entries),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                )
            }
        } else {
            items(items = entries, key = { it.entryId }) { entry ->
                AccountEntryRow(entry = entry, accountType = account.type)
                HorizontalDivider(modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
    }
}

@Composable
private fun AccountSummaryCard(account: Account) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (account.enabled) {
                            account.type.displayName()
                        } else {
                            stringResource(
                                R.string.account_disabled_suffix,
                                account.type.displayName(),
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(
                    if (account.type == AccountType.CREDIT) {
                        R.string.account_current_debt
                    } else {
                        R.string.account_current_balance
                    },
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatCents(account.balanceCents),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (account.type == AccountType.CREDIT) {
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    AccountMetric(
                        label = stringResource(R.string.account_credit_limit),
                        amountCents = account.creditLimitCents ?: 0L,
                        modifier = Modifier.weight(1f),
                    )
                    AccountMetric(
                        label = stringResource(R.string.account_remaining_credit),
                        amountCents = (account.creditLimitCents ?: 0L) - account.balanceCents,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(
                            R.string.account_billing_day,
                            account.billingDay?.toString() ?: "-",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(
                            R.string.account_due_day,
                            account.dueDay?.toString() ?: "-",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountMetric(
    label: String,
    amountCents: Long,
    modifier: Modifier = Modifier,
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
        )
    }
}

@Composable
private fun AccountEntryRow(
    entry: AccountLedgerEntry,
    accountType: AccountType,
) {
    val isCreditAccount = accountType == AccountType.CREDIT
    // 资产账户 DEBIT 为增加；信用卡余额是欠款，CREDIT 表示欠款增加。
    val increases = if (isCreditAccount) {
        entry.direction == EntryDirection.CREDIT
    } else {
        entry.direction == EntryDirection.DEBIT
    }
    val amountText = signedAmountText(entry.amountCents, increases)
    // 资产增加/欠款减少为绿色，资产减少/欠款增加为红色。
    val isFavorable = if (isCreditAccount) !increases else increases
    val amountColor = ledgerAmountColor(isFavorable)
    // 余额调整分录保存的是逻辑目标余额，改历史调整时当前余额还会叠加后续交易。
    val balanceLabel = when {
        entry.semanticType == SemanticType.ADJUSTMENT && isCreditAccount ->
            stringResource(R.string.account_adjustment_target_debt)

        entry.semanticType == SemanticType.ADJUSTMENT ->
            stringResource(R.string.account_adjustment_target_balance)

        isCreditAccount -> stringResource(R.string.account_debt_after)
        else -> stringResource(R.string.account_balance_after)
    }
    val subtitle = buildList {
        add(entry.semanticType.displayName())
        entry.subCategoryName?.takeIf { it.isNotBlank() }?.let { add(it) }
    }.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = TimeUtils.formatDateTimeForDisplay(entry.occurredAtEpoch),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (entry.note.isNotBlank()) {
                Text(
                    text = entry.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "$balanceLabel ${formatCents(entry.balanceAfterCents)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = amountText,
            style = MaterialTheme.typography.titleSmall,
            color = amountColor,
        )
    }
}

@Composable
private fun DetailCenteredHint(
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
private fun AccountDetailScreenPreview() {
    NiceNoteTheme {
        AccountDetailScreen(
            uiState = AccountDetailUiState(
                isLoading = false,
                account = Account(
                    id = "1",
                    type = AccountType.CREDIT,
                    name = "银行信用卡",
                    balanceCents = 1_280_00L,
                    creditLimitCents = 5_000_00L,
                    billingDay = 5,
                    dueDay = 20,
                    enabled = true,
                    createdAt = 0L,
                ),
                entries = listOf(
                    AccountLedgerEntry(
                        entryId = "e1",
                        groupId = "g1",
                        semanticType = SemanticType.EXPENSE,
                        direction = EntryDirection.CREDIT,
                        amountCents = 128_000L,
                        balanceAfterCents = 1_280_00L,
                        occurredAtEpoch = System.currentTimeMillis(),
                        note = "午饭",
                        subCategoryId = "food",
                        subCategoryName = "饮食",
                    ),
                    AccountLedgerEntry(
                        entryId = "e2",
                        groupId = "g2",
                        semanticType = SemanticType.CREDIT_CARD_REPAY,
                        direction = EntryDirection.DEBIT,
                        amountCents = 50_000L,
                        balanceAfterCents = 78_000L,
                        occurredAtEpoch = System.currentTimeMillis() - 86_400_000L,
                        note = "",
                        subCategoryId = null,
                        subCategoryName = null,
                    ),
                ),
            ),
        )
    }
}
