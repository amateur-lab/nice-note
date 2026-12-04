package com.nicenote.domain.repository

import com.nicenote.domain.model.InvestmentTradeDraft
import com.nicenote.domain.model.LedgerEntryDraft
import com.nicenote.domain.model.RecentRecord
import com.nicenote.domain.model.RecordDetail
import com.nicenote.domain.model.TransferGroup
import kotlinx.coroutines.flow.Flow

interface TransactionRepository {

    suspend fun recordGroup(
        group: TransferGroup,
        entries: List<LedgerEntryDraft>,
        positionTrade: InvestmentTradeDraft? = null,
    )

    /**
     * 修改交易组：同一事务内反向应用旧分录，再写入新交易组与分录。
     * newGroup.id 必须等于 oldGroupId。投资交易同时重算受影响持仓。
     */
    suspend fun updateGroup(
        oldGroupId: String,
        newGroup: TransferGroup,
        entries: List<LedgerEntryDraft>,
        positionTrade: InvestmentTradeDraft? = null,
    )

    /**
     * 删除交易组：同一事务内反向应用分录，再删除交易组及其分录。
     */
    suspend fun deleteGroup(groupId: String)

    suspend fun getRecordDetail(groupId: String): RecordDetail?

    fun observeRecentRecords(limit: Int): Flow<List<RecentRecord>>
}
