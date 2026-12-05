package lab.amateur.note.presentation.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import lab.amateur.note.domain.exception.CreditLimitExceededException
import lab.amateur.note.domain.exception.InsufficientBalanceException
import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.model.Counterparty
import lab.amateur.note.domain.model.DebtItem
import lab.amateur.note.domain.model.Project
import lab.amateur.note.domain.model.RecentExpense
import lab.amateur.note.domain.model.RecordDetail
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.SubCategory
import lab.amateur.note.domain.model.TradeSide
import lab.amateur.note.domain.usecase.DeleteRecordUseCase
import lab.amateur.note.domain.usecase.GetAccountsUseCase
import lab.amateur.note.domain.usecase.GetCounterpartiesUseCase
import lab.amateur.note.domain.usecase.GetOpenDebtsUseCase
import lab.amateur.note.domain.usecase.GetProjectsUseCase
import lab.amateur.note.domain.usecase.GetRecentExpensesUseCase
import lab.amateur.note.domain.usecase.GetRecordDetailUseCase
import lab.amateur.note.domain.usecase.GetSubCategoriesUseCase
import lab.amateur.note.domain.usecase.RecordAdjustmentUseCase
import lab.amateur.note.domain.usecase.RecordCreditCardRepayUseCase
import lab.amateur.note.domain.usecase.RecordDebtBorrowUseCase
import lab.amateur.note.domain.usecase.RecordDebtLendUseCase
import lab.amateur.note.domain.usecase.RecordDebtReceiveUseCase
import lab.amateur.note.domain.usecase.RecordDebtRepayUseCase
import lab.amateur.note.domain.usecase.RecordInvestmentTradeUseCase
import lab.amateur.note.domain.usecase.RecordRefundUseCase
import lab.amateur.note.domain.usecase.RecordTransactionUseCase
import lab.amateur.note.domain.usecase.RecordTransferUseCase
import lab.amateur.note.domain.usecase.UpdateRecordUseCase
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
    val projectId: String? = null,
    val targetAccountId: String? = null,
    val tradeSide: TradeSide? = null,
    val counterpartyName: String? = null,
    val dueDateEpoch: Long? = null,
    /** 收款/还款关联债务的 issue_group_id；借出/借入为 null。 */
    val debtIssueGroupId: String? = null,
    /** 退款/报销可选关联的原支出交易组；其他类型为 null。 */
    val linkedExpenseGroupId: String? = null,
    /** 余额调整的目标余额；其他类型为 null。 */
    val targetBalanceCents: Long? = null,
)

data class RecordEditUiState(
    val accounts: List<Account> = emptyList(),
    val counterparties: List<Counterparty> = emptyList(),
    val openDebts: List<DebtItem> = emptyList(),
    val recentExpenses: List<RecentExpense> = emptyList(),
    val subCategories: List<SubCategory> = emptyList(),
    val areSubCategoriesLoaded: Boolean = false,
    val projects: List<Project> = emptyList(),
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
    getCounterparties: GetCounterpartiesUseCase,
    getOpenDebts: GetOpenDebtsUseCase,
    getRecentExpenses: GetRecentExpensesUseCase,
    getSubCategories: GetSubCategoriesUseCase,
    getProjects: GetProjectsUseCase,
    private val getRecordDetail: GetRecordDetailUseCase,
    private val recordTransaction: RecordTransactionUseCase,
    private val recordRefund: RecordRefundUseCase,
    private val recordAdjustment: RecordAdjustmentUseCase,
    private val recordCreditCardRepay: RecordCreditCardRepayUseCase,
    private val recordTransfer: RecordTransferUseCase,
    private val recordInvestmentTrade: RecordInvestmentTradeUseCase,
    private val recordDebtLend: RecordDebtLendUseCase,
    private val recordDebtBorrow: RecordDebtBorrowUseCase,
    private val recordDebtReceive: RecordDebtReceiveUseCase,
    private val recordDebtRepay: RecordDebtRepayUseCase,
    private val updateRecord: UpdateRecordUseCase,
    private val deleteRecord: DeleteRecordUseCase,
) : ViewModel() {

    private val actionState = MutableStateFlow(RecordActionState())
    private val detailState = MutableStateFlow<RecordDetailState>(RecordDetailState.None)
    private var editingGroupId: String? = null

    val uiState: StateFlow<RecordEditUiState> = combine(
        getAccounts(),
        getCounterparties(),
        getOpenDebts(),
        actionState,
        detailState,
    ) { accounts, counterparties, openDebts, action, detail ->
        RecordEditUiState(
            accounts = accounts.filter { it.enabled },
            counterparties = counterparties,
            openDebts = openDebts,
            isLoading = false,
            isSaving = action.isSaving,
            errorMessage = action.errorMessage,
            saveCompleted = action.saveCompleted,
            deleteCompleted = action.deleteCompleted,
            editingDetail = (detail as? RecordDetailState.Loaded)?.detail,
            isDetailLoading = detail is RecordDetailState.Loading,
            detailErrorMessage = (detail as? RecordDetailState.Failed)?.message,
        )
    }.combine(getRecentExpenses()) { state, recentExpenses ->
        state.copy(recentExpenses = recentExpenses)
    }.combine(getSubCategories()) { state, subCategories ->
        state.copy(
            subCategories = subCategories,
            areSubCategoriesLoaded = true,
        )
    }.combine(getProjects()) { state, projects ->
        state.copy(projects = projects)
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
                    val linkedGroupId = when (input.semanticType) {
                        SemanticType.DEBT_RECEIVE,
                        SemanticType.DEBT_REPAY -> requireNotNull(input.debtIssueGroupId) {
                            "请选择要冲减的债务"
                        }

                        SemanticType.REFUND -> input.linkedExpenseGroupId
                        SemanticType.ADJUSTMENT -> null

                        // 切换类型时不沿用旧记录的关联组，避免把债务关联带到支出等类型上。
                        else -> if (input.semanticType == detail.semanticType) {
                            detail.linkedGroupId
                        } else {
                            null
                        }
                    }
                    updateRecord(
                        groupId = editingId,
                        occurredAtEpoch = input.occurredAtEpoch,
                        semanticType = input.semanticType,
                        accountId = input.accountId,
                        targetAccountId = input.targetAccountId,
                        amountCents = input.amountCents,
                        subCategoryId = input.subCategoryId,
                        // 只有收入/支出在表单中维护细项；其他类型沿用原值，避免编辑时清空。
                        projectId = if (input.semanticType == SemanticType.EXPENSE ||
                            input.semanticType == SemanticType.INCOME
                        ) {
                            input.projectId
                        } else {
                            detail.projectId
                        },
                        linkedGroupId = linkedGroupId,
                        note = input.note,
                        tradeSide = input.tradeSide,
                        counterpartyName = input.counterpartyName,
                        dueDateEpoch = input.dueDateEpoch,
                        targetBalanceCents = input.targetBalanceCents,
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

                        SemanticType.INVEST_TRADE -> recordInvestmentTrade(
                            accountId = input.accountId,
                            side = requireNotNull(input.tradeSide) { "请选择买卖方向" },
                            amountCents = input.amountCents,
                            note = input.note,
                            occurredAtEpoch = input.occurredAtEpoch,
                        )

                        SemanticType.DEBT_LEND -> recordDebtLend(
                            accountId = input.accountId,
                            counterpartyName = requireNotNull(input.counterpartyName) {
                                "请输入往来对象"
                            },
                            dueDateEpoch = requireNotNull(input.dueDateEpoch) {
                                "请选择约定还款日"
                            },
                            amountCents = input.amountCents,
                            note = input.note,
                            occurredAtEpoch = input.occurredAtEpoch,
                        )

                        SemanticType.DEBT_BORROW -> recordDebtBorrow(
                            accountId = input.accountId,
                            counterpartyName = requireNotNull(input.counterpartyName) {
                                "请输入往来对象"
                            },
                            dueDateEpoch = requireNotNull(input.dueDateEpoch) {
                                "请选择约定还款日"
                            },
                            amountCents = input.amountCents,
                            note = input.note,
                            occurredAtEpoch = input.occurredAtEpoch,
                        )

                        SemanticType.DEBT_RECEIVE -> recordDebtReceive(
                            accountId = input.accountId,
                            debtIssueGroupId = requireNotNull(input.debtIssueGroupId) {
                                "请选择要冲减的债务"
                            },
                            amountCents = input.amountCents,
                            note = input.note,
                            occurredAtEpoch = input.occurredAtEpoch,
                        )

                        SemanticType.DEBT_REPAY -> recordDebtRepay(
                            accountId = input.accountId,
                            debtIssueGroupId = requireNotNull(input.debtIssueGroupId) {
                                "请选择要冲减的债务"
                            },
                            amountCents = input.amountCents,
                            note = input.note,
                            occurredAtEpoch = input.occurredAtEpoch,
                        )

                        SemanticType.REFUND -> recordRefund(
                            accountId = input.accountId,
                            amountCents = input.amountCents,
                            note = input.note,
                            occurredAtEpoch = input.occurredAtEpoch,
                            linkedExpenseGroupId = input.linkedExpenseGroupId,
                        )

                        SemanticType.ADJUSTMENT -> recordAdjustment(
                            accountId = input.accountId,
                            targetBalanceCents = requireNotNull(input.targetBalanceCents) {
                                "请输入目标余额"
                            },
                            note = input.note,
                            occurredAtEpoch = input.occurredAtEpoch,
                        )

                        else -> recordTransaction(
                            semanticType = input.semanticType,
                            accountId = input.accountId,
                            amountCents = input.amountCents,
                            subCategoryId = input.subCategoryId,
                            projectId = input.projectId,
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
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = e.message ?: "删除失败，请重试")
                }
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
