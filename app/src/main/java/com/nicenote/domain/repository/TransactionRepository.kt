package com.nicenote.domain.repository

import com.nicenote.domain.model.DebtInput
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.RecentRecord
import com.nicenote.domain.model.RecordDetail
import com.nicenote.domain.model.TransferGroup
import kotlinx.coroutines.flow.Flow

interface TransactionRepository {

    /**
     * 写入交易组。借出/借入需要同时提供 [debtInput]，
     * 由 TransactionManager 在同一事务内创建往来对象与债务记录。
     */
    suspend fun recordGroup(
        group: TransferGroup,
        entries: List<LedgerEntryDraft>,
        debtInput: DebtInput? = null,
    )

    /**
     * 修改交易组：同一事务内反向应用旧分录与旧债务冲减，再写入新交易组与分录。
     * newGroup.id 必须等于 oldGroupId。
     */
    suspend fun updateGroup(
        oldGroupId: String,
        newGroup: TransferGroup,
        entries: List<LedgerEntryDraft>,
        debtInput: DebtInput? = null,
    )

    /**
     * 删除交易组：同一事务内反向应用分录，再删除交易组及其分录。
     */
    suspend fun deleteGroup(groupId: String)

    suspend fun getRecordDetail(groupId: String): RecordDetail?

    fun observeRecentRecords(limit: Int): Flow<List<RecentRecord>>
}
