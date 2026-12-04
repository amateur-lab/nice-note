package com.nicenote.presentation.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.nicenote.domain.exception.DuplicateAccountNameException
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.RecentRecord
import com.nicenote.domain.usecase.AddAccountUseCase
import com.nicenote.domain.usecase.GetDashboardUseCase
import com.nicenote.domain.usecase.GetRecentRecordsUseCase
import com.nicenote.domain.usecase.GetSubCategoriesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val RECENT_RECORDS_PAGE_SIZE = 20

data class AccountListUiState(
    /** 净资产快照，与账户透视顶部资产卡片同口径。 */
    val netAssetsCents: Long = 0L,
    /** 用于空态引导：没有任何账户时提示先新增账户。 */
    val hasAccounts: Boolean = false,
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
    getDashboard: GetDashboardUseCase,
    getRecentRecords: GetRecentRecordsUseCase,
    getSubCategories: GetSubCategoriesUseCase,
    private val addAccountUseCase: AddAccountUseCase,
) : ViewModel() {

    private val dialogState = MutableStateFlow(AddAccountDialogState())

    /**
     * 最近记录分页流。Pager 放在 ViewModel，Room 提供 PagingSource；
     * cachedIn 让旋转屏幕/切换 Tab 后保留已加载页，避免重复查询。
     */
    val recentRecords: Flow<PagingData<RecentRecord>> = Pager(
        config = PagingConfig(
            pageSize = RECENT_RECORDS_PAGE_SIZE,
            initialLoadSize = RECENT_RECORDS_PAGE_SIZE,
            enablePlaceholders = false,
        ),
        pagingSourceFactory = { getRecentRecords.pagingSource() },
    ).flow.cachedIn(viewModelScope)

    val uiState: StateFlow<AccountListUiState> = combine(
        // 复用账户透视的聚合数据：净资产与账户/债务快照口径完全一致。
        getDashboard(),
        getSubCategories(),
        dialogState,
    ) { dashboard, subCategories, dialog ->
        AccountListUiState(
            netAssetsCents = dashboard.assetSnapshot().netAssetsCents,
            hasAccounts = dashboard.accounts.isNotEmpty(),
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
