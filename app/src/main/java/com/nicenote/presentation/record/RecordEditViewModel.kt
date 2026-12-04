package com.nicenote.presentation.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nicenote.domain.exception.CreditLimitExceededException
import com.nicenote.domain.exception.InsufficientBalanceException
import com.nicenote.domain.exception.InsufficientHoldingException
import com.nicenote.domain.model.Account
import com.nicenote.domain.model.RecordDetail
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TradeSide
import com.nicenote.domain.usecase.DeleteRecordUseCase
import com.nicenote.domain.usecase.GetAccountsUseCase
import com.nicenote.domain.usecase.GetRecordDetailUseCase
import com.nicenote.domain.usecase.RecordCreditCardRepayUseCase
import com.nicenote.domain.usecase.RecordInvestmentTradeUseCase
import com.nicenote.domain.usecase.RecordInvestTransferUseCase
import com.nicenote.domain.usecase.RecordTransactionUseCase
import com.nicenote.domain.usecase.RecordTransferUseCase
import com.nicenote.domain.usecase.UpdateRecordUseCase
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
    val occurredAtEpoch: Long,
    val targetAccountId: String? = null,
    val tradeSymbol: String? = null,
    val tradeSide: TradeSide? = null,
    val quantityMilli: Long? = null,
    val unitPriceCents: Long? = null,
)

data class RecordEditUiState(
    val accounts: List<Account> = emptyList(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val saveCompleted: Boolean = false,
    val deleteCompleted: Boolean = false,
    val editingDetail: RecordDetail? = null,
    val isDetailLoading: Boolean = false,
    val detailErrorMessage: String? = null,
)

private data class RecordActionState(
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val saveCompleted: Boolean = false,
    val deleteCompleted: Boolean = false,
)

private sealed interface RecordDetailState {
    data object None : RecordDetailState
    data object Loading : RecordDetailState
    data class Loaded(val detail: RecordDetail) : RecordDetailState
    data class Failed(val message: String) : RecordDetailState
}

@HiltViewModel
class RecordEditViewModel @Inject constructor(
    getAccounts: GetAccountsUseCase,
    private val getRecordDetail: GetRecordDetailUseCase,
    private val recordTransaction: RecordTransactionUseCase,
    private val recordCreditCardRepay: RecordCreditCardRepayUseCase,
    private val recordTransfer: RecordTransferUseCase,
    private val recordInvestTransfer: RecordInvestTransferUseCase,
    private val recordInvestmentTrade: RecordInvestmentTradeUseCase,
    private val updateRecord: UpdateRecordUseCase,
    private val deleteRecord: DeleteRecordUseCase,
) : ViewModel() {

    private val actionState = MutableStateFlow(RecordActionState())
    private val detailState = MutableStateFlow<RecordDetailState>(RecordDetailState.None)
    private var editingGroupId: String? = null

    val uiState: StateFlow<RecordEditUiState> = combine(
        getAccounts(),
        actionState,
        detailState,
    ) { accounts, action, detail ->
        RecordEditUiState(
            accounts = accounts.filter { it.enabled },
            isLoading = false,
            isSaving = action.isSaving,
            errorMessage = action.errorMessage,
            saveCompleted = action.saveCompleted,
            deleteCompleted = action.deleteCompleted,
            editingDetail = (detail as? RecordDetailState.Loaded)?.detail,
            isDetailLoading = detail is RecordDetailState.Loading,
            detailErrorMessage = (detail as? RecordDetailState.Failed)?.message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RecordEditUiState(),
    )

    fun start(groupId: String?) {
        editingGroupId = groupId
        actionState.value = RecordActionState()

        if (groupId == null) {
            detailState.value = RecordDetailState.None
            return
        }

        detailState.value = RecordDetailState.Loading
        viewModelScope.launch {
            val loaded = try {
                val detail = getRecordDetail(groupId)
                if (detail != null) {
                    RecordDetailState.Loaded(detail)
                } else {
                    RecordDetailState.Failed("记录不存在或暂不支持修改")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                RecordDetailState.Failed("记录加载失败")
            }
            // 若期间切换到了其他记录，丢弃旧结果
            if (editingGroupId == groupId) {
                detailState.value = loaded
            }
        }
    }

    fun save(input: RecordInput) {
        if (actionState.value.isSaving) return
        viewModelScope.launch {
            actionState.update {
                it.copy(
                    isSaving = true,
                    errorMessage = null,
                    saveCompleted = false,
                    deleteCompleted = false,
                )
            }
            try {
                val editingId = editingGroupId
                if (editingId != null) {
                    val detail = (detailState.value as? RecordDetailState.Loaded)?.detail
                        ?: throw IllegalStateException("记录尚未加载")
                    updateRecord(
                        groupId = editingId,
                        occurredAtEpoch = input.occurredAtEpoch,
                        semanticType = input.semanticType,
                        accountId = input.accountId,
                        targetAccountId = input.targetAccountId,
                        amountCents = input.amountCents,
                        subCategoryId = input.subCategoryId,
                        projectId = detail.projectId,
                        linkedGroupId = detail.linkedGroupId,
                        note = input.note,
                        tradeSymbol = input.tradeSymbol,
                        tradeSide = input.tradeSide,
                        quantityMilli = input.quantityMilli,
                        unitPriceCents = input.unitPriceCents,
                    )
                } else {
                    when (input.semanticType) {
                        SemanticType.CREDIT_CARD_REPAY -> recordCreditCardRepay(
                            payerAccountId = input.accountId,
                            creditCardAccountId = requireNotNull(input.targetAccountId) {
                                "请选择要还款的信用卡"
                            },
                            amountCents = input.amountCents,
                            note = input.note,
                            occurredAtEpoch = input.occurredAtEpoch,
                        )

                        SemanticType.TRANSFER -> recordTransfer(
                            fromAccountId = input.accountId,
                            toAccountId = requireNotNull(input.targetAccountId) {
                                "请选择转入账户"
                            },
                            amountCents = input.amountCents,
                            note = input.note,
                            occurredAtEpoch = input.occurredAtEpoch,
                        )

                        SemanticType.INVEST_TRANSFER -> recordInvestTransfer(
                            fromAccountId = input.accountId,
                            investmentAccountId = requireNotNull(input.targetAccountId) {
                                "请选择投资账户"
                            },
                            amountCents = input.amountCents,
                            note = input.note,
                            occurredAtEpoch = input.occurredAtEpoch,
                        )

                        SemanticType.INVEST_TRADE -> recordInvestmentTrade(
                            accountId = input.accountId,
                            symbol = requireNotNull(input.tradeSymbol) {
                                "请填写标的名称/代码"
                            },
                            side = requireNotNull(input.tradeSide) { "请选择买卖方向" },
                            quantityMilli = requireNotNull(input.quantityMilli) {
                                "请填写数量"
                            },
                            unitPriceCents = requireNotNull(input.unitPriceCents) {
                                "请填写单价"
                            },
                            note = input.note,
                            occurredAtEpoch = input.occurredAtEpoch,
                        )

                        else -> recordTransaction(
                            semanticType = input.semanticType,
                            accountId = input.accountId,
                            amountCents = input.amountCents,
                            subCategoryId = input.subCategoryId,
                            note = input.note,
                            occurredAtEpoch = input.occurredAtEpoch,
                        )
                    }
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
            } catch (e: InsufficientHoldingException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = e.message ?: "持仓数量不足")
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

    fun delete() {
        val editingId = editingGroupId ?: return
        if (actionState.value.isSaving) return
        viewModelScope.launch {
            actionState.update {
                it.copy(isSaving = true, errorMessage = null, deleteCompleted = false)
            }
            try {
                deleteRecord(editingId)
                actionState.update { it.copy(isSaving = false, deleteCompleted = true) }
            } catch (e: InsufficientBalanceException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = e.message ?: "账户余额不足，无法删除")
                }
            } catch (e: CreditLimitExceededException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = e.message ?: "信用卡额度不足，无法删除")
                }
            } catch (e: InsufficientHoldingException) {
                actionState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = e.message ?: "持仓数量不足，无法删除",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = "删除失败，请重试")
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

    fun consumeDeleteCompleted() {
        actionState.update { it.copy(deleteCompleted = false) }
    }
}
