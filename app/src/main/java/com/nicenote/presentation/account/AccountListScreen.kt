package com.nicenote.presentation.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nicenote.domain.model.Account
import com.nicenote.domain.model.AccountType
import com.nicenote.presentation.theme.NiceNoteTheme
import com.nicenote.presentation.util.formatCents

@Composable
fun AccountListRoute(
    viewModel: AccountListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AccountListScreen(uiState = uiState)
}

@Composable
fun AccountListScreen(
    uiState: AccountListUiState,
    modifier: Modifier = Modifier,
) {
    when {
        uiState.isLoading -> CenteredHint(text = "加载中…", modifier = modifier)
        uiState.accounts.isEmpty() -> CenteredHint(text = "暂无账户", modifier = modifier)
        else -> AccountList(accounts = uiState.accounts, modifier = modifier)
    }
}

@Composable
private fun AccountList(
    accounts: List<Account>,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxSize()) {
        items(items = accounts, key = { it.id }) { account ->
            AccountRow(account = account)
            HorizontalDivider()
        }
    }
}

@Composable
private fun AccountRow(account: Account) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = account.name,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = formatCents(account.balanceCents),
            style = MaterialTheme.typography.titleMedium,
        )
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

@Preview(showBackground = true)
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
                        name = "信用卡",
                        balanceCents = 500_00L,
                        creditLimitCents = 5_000_00L,
                        billingDay = 5,
                        dueDay = 20,
                        enabled = true,
                        createdAt = 1L,
                    ),
                ),
                isLoading = false,
            ),
        )
    }
}
