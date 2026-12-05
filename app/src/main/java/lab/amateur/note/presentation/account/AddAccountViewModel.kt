package lab.amateur.note.presentation.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import lab.amateur.note.domain.exception.DuplicateAccountNameException
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.usecase.AddAccountUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 新增账户弹窗状态。主界面 FAB 改为“记一笔”后，账户新增入口移到账户透视页。
 */
data class AddAccountUiState(
    val isVisible: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class AddAccountViewModel @Inject constructor(
    private val addAccountUseCase: AddAccountUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddAccountUiState())
    val uiState: StateFlow<AddAccountUiState> = _uiState.asStateFlow()

    fun onAddAccountClick() {
        _uiState.update { it.copy(isVisible = true, errorMessage = null) }
    }

    fun onDismiss() {
        if (_uiState.value.isSaving) return
        _uiState.value = AddAccountUiState()
    }

    fun addAccount(
        name: String,
        initialBalanceCents: Long,
        type: AccountType,
        creditLimitCents: Long?,
        billingDay: Int?,
        dueDay: Int?,
    ) {
        if (_uiState.value.isSaving) return

        if (type == AccountType.CREDIT) {
            if (creditLimitCents == null || billingDay == null || dueDay == null) {
                _uiState.update {
                    it.copy(errorMessage = "请填写信用卡额度、账单日和还款日")
                }
                return
            }
            if (billingDay !in 1..28 || dueDay !in 1..28) {
                _uiState.update {
                    it.copy(errorMessage = "账单日和还款日必须在 1-28 之间")
                }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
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
                _uiState.value = AddAccountUiState()
            } catch (e: DuplicateAccountNameException) {
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = "账户名称已存在")
                }
            } catch (e: IllegalArgumentException) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = e.message ?: "保存失败，请重试",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = "保存失败，请重试")
                }
            }
        }
    }
}
