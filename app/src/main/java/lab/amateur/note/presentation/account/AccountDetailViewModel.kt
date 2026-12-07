package lab.amateur.note.presentation.account

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import lab.amateur.note.R
import lab.amateur.note.domain.exception.DuplicateAccountNameException
import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.model.AccountLedgerEntry
import lab.amateur.note.domain.usecase.DeleteAccountUseCase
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
    val isDeleteDialogVisible: Boolean = false,
    val isDeleting: Boolean = false,
    /** 已确认该账户有流水引用，删除按钮置灰。 */
    val deleteBlocked: Boolean = false,
    /** 一次性 Toast 文案资源；消费后清空。 */
    val messageRes: Int? = null,
    /** 删除成功事件；界面据此返回上一页。 */
    val isDeleted: Boolean = false,
)

private data class AccountDetailActionState(
    val isEditorVisible: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val isDeleteDialogVisible: Boolean = false,
    val isDeleting: Boolean = false,
    val deleteBlocked: Boolean = false,
    val messageRes: Int? = null,
    val isDeleted: Boolean = false,
)

@HiltViewModel
class AccountDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    getAccountDetail: GetAccountDetailUseCase,
    private val updateAccount: UpdateAccountUseCase,
    private val deleteAccountUseCase: DeleteAccountUseCase,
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
            isDeleteDialogVisible = action.isDeleteDialogVisible,
            isDeleting = action.isDeleting,
            deleteBlocked = action.deleteBlocked,
            messageRes = action.messageRes,
            isDeleted = action.isDeleted,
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

    fun onDeleteClick() {
        if (actionState.value.isDeleting || actionState.value.deleteBlocked) return
        actionState.update {
            it.copy(isDeleteDialogVisible = true, messageRes = null)
        }
    }

    fun onDismissDeleteDialog() {
        if (actionState.value.isDeleting) return
        actionState.update { it.copy(isDeleteDialogVisible = false) }
    }

    /**
     * 物理删除账户。存在历史流水时不删除，Toast 提示并把删除按钮置灰；
     * 删除成功后置位 [AccountDetailUiState.isDeleted]，由界面返回上一页。
     */
    fun deleteAccount() {
        if (actionState.value.isDeleting || actionState.value.isDeleted) return
        viewModelScope.launch {
            actionState.update { it.copy(isDeleting = true, messageRes = null) }
            try {
                val deleted = deleteAccountUseCase(accountId)
                actionState.update { state ->
                    if (deleted) {
                        state.copy(
                            isDeleting = false,
                            isDeleteDialogVisible = false,
                            isDeleted = true,
                        )
                    } else {
                        state.copy(
                            isDeleting = false,
                            isDeleteDialogVisible = false,
                            deleteBlocked = true,
                            messageRes = R.string.account_delete_blocked,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                actionState.update {
                    it.copy(
                        isDeleting = false,
                        isDeleteDialogVisible = false,
                        messageRes = R.string.account_delete_failed,
                    )
                }
            }
        }
    }

    /** Toast 展示后清空一次性消息，避免重组或旋转屏幕时重复弹出。 */
    fun consumeMessage() {
        actionState.update { it.copy(messageRes = null) }
    }
}
