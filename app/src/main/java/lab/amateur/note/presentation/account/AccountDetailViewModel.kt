package lab.amateur.note.presentation.account

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import lab.amateur.note.domain.exception.DuplicateAccountNameException
import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.model.AccountLedgerEntry
import lab.amateur.note.domain.usecase.GetAccountDetailUseCase
import lab.amateur.note.domain.usecase.UpdateAccountUseCase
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

data class AccountDetailUiState(
    val isLoading: Boolean = true,
    val account: Account? = null,
    val entries: List<AccountLedgerEntry> = emptyList(),
    val isEditorVisible: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

private data class AccountDetailActionState(
    val isEditorVisible: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class AccountDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    getAccountDetail: GetAccountDetailUseCase,
    private val updateAccount: UpdateAccountUseCase,
) : ViewModel() {

    private val accountId: String = checkNotNull(savedStateHandle.get<String>("accountId")) {
        "缺少账户 id"
    }

    private val actionState = MutableStateFlow(AccountDetailActionState())

    val uiState: StateFlow<AccountDetailUiState> = combine(
        getAccountDetail(accountId),
        actionState,
    ) { detail, action ->
        AccountDetailUiState(
            isLoading = false,
            account = detail?.account,
            entries = detail?.entries.orEmpty(),
            isEditorVisible = action.isEditorVisible,
            isSaving = action.isSaving,
            errorMessage = action.errorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AccountDetailUiState(),
    )

    fun onEditClick() {
        actionState.update { it.copy(isEditorVisible = true, errorMessage = null) }
    }

    fun onDismissEditor() {
        if (actionState.value.isSaving) return
        actionState.update { it.copy(isEditorVisible = false, errorMessage = null) }
    }

    fun saveAccount(
        name: String,
        creditLimitCents: Long?,
        billingDay: Int?,
        dueDay: Int?,
        enabled: Boolean,
    ) {
        if (actionState.value.isSaving) return
        viewModelScope.launch {
            actionState.update { it.copy(isSaving = true, errorMessage = null) }
            try {
                updateAccount(
                    accountId = accountId,
                    name = name,
                    creditLimitCents = creditLimitCents,
                    billingDay = billingDay,
                    dueDay = dueDay,
                    enabled = enabled,
                )
                actionState.update { it.copy(isSaving = false, isEditorVisible = false) }
            } catch (e: DuplicateAccountNameException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = "账户名称已存在")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = e.message ?: "保存失败，请重试")
                }
            } catch (_: Exception) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = "保存失败，请重试")
                }
            }
        }
    }
}
