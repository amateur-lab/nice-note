package lab.amateur.note.domain.repository

import androidx.paging.PagingSource
import lab.amateur.note.domain.model.AdjustmentInput
import lab.amateur.note.domain.model.DebtInput
import lab.amateur.note.domain.model.LedgerEntryDraft
import lab.amateur.note.domain.model.RecentExpense
import lab.amateur.note.domain.model.RecentRecord
import lab.amateur.note.domain.model.RecordDetail
import lab.amateur.note.domain.model.TransferGroup
import kotlinx.coroutines.flow.Flow

interface TransactionRepository {

    /**
     * 写入交易组。借出/借入需要同时提供 [debtInput]，
     * 由 TransactionManager 在同一事务内创建往来对象与债务记录。
     * 余额调整不传 entries，改为提供 [adjustmentInput]，由事务内根据目标余额计算差额。
     */
    suspend fun recordGroup(
        group: TransferGroup,
        entries: List<LedgerEntryDraft>,
        debtInput: DebtInput? = null,
        adjustmentInput: AdjustmentInput? = null,
    )

    /**
     * 修改交易组：同一事务内反向应用旧分录与旧债务冲减，再写入新交易组与分录。
     * newGroup.id 必须等于 oldGroupId。余额调整的差额在回滚旧分录后重新计算。
     */
    suspend fun updateGroup(
        oldGroupId: String,
        newGroup: TransferGroup,
        entries: List<LedgerEntryDraft>,
        debtInput: DebtInput? = null,
        adjustmentInput: AdjustmentInput? = null,
    )

    /**
     * 删除交易组：同一事务内反向应用分录，再删除交易组及其分录。
     */
    suspend fun deleteGroup(groupId: String)

    suspend fun getRecordDetail(groupId: String): RecordDetail?

    /**
     * 最近记录分页数据源。Key 为 Room 生成的分页偏移量；每页大小由 Pager 决定，
     * 交易组 id 在查询结果中唯一，作为列表项稳定 Key。
     */
    fun recentRecordsPagingSource(): PagingSource<Int, RecentRecord>

    /** 最近支出记录，供退款/报销表单选择关联原支出。 */
    fun observeRecentExpenses(limit: Int): Flow<List<RecentExpense>>
}
