package com.nicenote.presentation.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nicenote.domain.exception.CreditLimitExceededException
import com.nicenote.domain.exception.InsufficientBalanceException
import com.nicenote.domain.model.Account
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.usecase.GetAccountsUseCase
import com.nicenote.domain.usecase.RecordCreditCardRepayUseCase
import com.nicenote.domain.usecase.RecordTransactionUseCase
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

data class RecordInput(
    val semanticType: SemanticType,
    val accountId: String,
    val amountCents: Long,
    val subCategoryId: String?,
    val note: String,
    val targetAccountId: String? = null,
)

data class RecordEditUiState(
    val accounts: List<Account> = emptyList(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val saveCompleted: Boolean = false,
)

private data class RecordActionState(
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val saveCompleted: Boolean = false,
)

@HiltViewModel
class RecordEditViewModel @Inject constructor(
    getAccounts: GetAccountsUseCase,
    private val recordTransaction: RecordTransactionUseCase,
    private val recordCreditCardRepay: RecordCreditCardRepayUseCase,
) : ViewModel() {

    private val actionState = MutableStateFlow(RecordActionState())

    val uiState: StateFlow<RecordEditUiState> = combine(
        getAccounts(),
        actionState,
    ) { accounts, action ->
        RecordEditUiState(
            accounts = accounts.filter { it.enabled },
            isLoading = false,
            isSaving = action.isSaving,
            errorMessage = action.errorMessage,
            saveCompleted = action.saveCompleted,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RecordEditUiState(),
    )

    fun save(input: RecordInput) {
        if (actionState.value.isSaving) return
        viewModelScope.launch {
            actionState.update {
                it.copy(isSaving = true, errorMessage = null, saveCompleted = false)
            }
            try {
                if (input.semanticType == SemanticType.CREDIT_CARD_REPAY) {
                    recordCreditCardRepay(
                        payerAccountId = input.accountId,
                        creditCardAccountId = requireNotNull(input.targetAccountId) {
                            "请选择要还款的信用卡"
                        },
                        amountCents = input.amountCents,
                        note = input.note,
                    )
                } else {
                    recordTransaction(
                        semanticType = input.semanticType,
                        accountId = input.accountId,
                        amountCents = input.amountCents,
                        subCategoryId = input.subCategoryId,
                        note = input.note,
                    )
                }
                actionState.update { it.copy(isSaving = false, saveCompleted = true) }
            } catch (e: InsufficientBalanceException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = e.message ?: "账户余额不足")
                }
            } catch (e: CreditLimitExceededException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = e.message ?: "信用卡额度不足")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = "保存失败，请重试")
                }
            }
        }
    }

    fun reset() {
        actionState.value = RecordActionState()
    }

    fun consumeSaveCompleted() {
        actionState.update { it.copy(saveCompleted = false) }
    }
}
