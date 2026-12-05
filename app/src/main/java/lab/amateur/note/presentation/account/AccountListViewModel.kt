package lab.amateur.note.presentation.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import lab.amateur.note.domain.model.RecentRecord
import lab.amateur.note.domain.usecase.GetDashboardUseCase
import lab.amateur.note.domain.usecase.GetRecentRecordsUseCase
import lab.amateur.note.domain.usecase.GetSubCategoriesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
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
)

@HiltViewModel
class AccountListViewModel @Inject constructor(
    getDashboard: GetDashboardUseCase,
    getRecentRecords: GetRecentRecordsUseCase,
    getSubCategories: GetSubCategoriesUseCase,
) : ViewModel() {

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
    ) { dashboard, subCategories ->
        AccountListUiState(
            netAssetsCents = dashboard.assetSnapshot().netAssetsCents,
            hasAccounts = dashboard.accounts.isNotEmpty(),
            subCategoryNames = subCategories.associate { it.id to it.name },
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AccountListUiState(),
    )
}
