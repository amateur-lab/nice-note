package com.nicenote.presentation.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nicenote.domain.model.Account
import com.nicenote.domain.usecase.GetAccountsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class AccountListUiState(
    val accounts: List<Account> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class AccountListViewModel @Inject constructor(
    getAccounts: GetAccountsUseCase,
) : ViewModel() {

    val uiState: StateFlow<AccountListUiState> = getAccounts()
        .map { accounts ->
            AccountListUiState(accounts = accounts, isLoading = false)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AccountListUiState(),
        )
}
