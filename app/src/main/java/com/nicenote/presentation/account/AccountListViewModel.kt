package com.nicenote.presentation.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nicenote.domain.exception.DuplicateAccountNameException
import com.nicenote.domain.model.Account
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.RecentRecord
import com.nicenote.domain.usecase.AddAccountUseCase
import com.nicenote.domain.usecase.GetAccountsUseCase
import com.nicenote.domain.usecase.GetRecentRecordsUseCase
import com.nicenote.domain.usecase.GetSubCategoriesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AccountListUiState(
    val accounts: List<Account> = emptyList(),
    val recentRecords: List<RecentRecord> = emptyList(),
    /** sub_category_id -> 当前名称；分类改名后最近记录同步展示新名。 */
    val subCategoryNames: Map<String, String> = emptyMap(),
    val isLoading: Boolean = true,
    val isAddDialogVisible: Boolean = false,
    val isSaving: Boolean = false,
    val addAccountError: String? = null,
)

private data class AddAccountDialogState(
    val isVisible: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class AccountListViewModel @Inject constructor(
    getAccounts: GetAccountsUseCase,
    getRecentRecords: GetRecentRecordsUseCase,
    getSubCategories: GetSubCategoriesUseCase,
    private val addAccountUseCase: AddAccountUseCase,
) : ViewModel() {

    private val dialogState = MutableStateFlow(AddAccountDialogState())

    val uiState: StateFlow<AccountListUiState> = combine(
        getAccounts(),
        getRecentRecords(),
        getSubCategories(),
        dialogState,
    ) { accounts, recentRecords, subCategories, dialog ->
        AccountListUiState(
            accounts = accounts,
            recentRecords = recentRecords,
            subCategoryNames = subCategories.associate { it.id to it.name },
            isLoading = false,
            isAddDialogVisible = dialog.isVisible,
            isSaving = dialog.isSaving,
            addAccountError = dialog.errorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AccountListUiState(),
    )

    fun onAddAccountClick() {
        dialogState.update { it.copy(isVisible = true, errorMessage = null) }
    }

    fun onAddAccountDismiss() {
        if (dialogState.value.isSaving) return
        dialogState.value = AddAccountDialogState()
    }

    fun addAccount(
        name: String,
        initialBalanceCents: Long,
        type: AccountType,
        creditLimitCents: Long?,
        billingDay: Int?,
        dueDay: Int?,
    ) {
        if (dialogState.value.isSaving) return

        if (type == AccountType.CREDIT) {
            if (creditLimitCents == null || billingDay == null || dueDay == null) {
                dialogState.update {
                    it.copy(errorMessage = "请填写信用卡额度、账单日和还款日")
                }
                return
            }
            if (billingDay !in 1..28 || dueDay !in 1..28) {
                dialogState.update {
                    it.copy(errorMessage = "账单日和还款日必须在 1-28 之间")
                }
                return
            }
        }

        viewModelScope.launch {
            dialogState.update { it.copy(isSaving = true, errorMessage = null) }
            try {
                addAccountUseCase(
                    name = name,
                    type = type,
                    initialBalanceCents = initialBalanceCents,
                    creditLimitCents = if (type == AccountType.CREDIT) creditLimitCents else null,
                    billingDay = if (type == AccountType.CREDIT) billingDay else null,
                    dueDay = if (type == AccountType.CREDIT) dueDay else null,
                )
                // 保存成功后关闭对话框；列表由 Room Flow 自动刷新
                dialogState.value = AddAccountDialogState()
            } catch (e: DuplicateAccountNameException) {
                dialogState.update {
                    it.copy(isSaving = false, errorMessage = "账户名称已存在")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                dialogState.update {
                    it.copy(isSaving = false, errorMessage = "保存失败，请重试")
                }
            }
        }
    }
}
