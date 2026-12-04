package com.nicenote.domain.usecase

import androidx.paging.PagingSource
import com.nicenote.domain.model.RecentRecord
import com.nicenote.domain.repository.TransactionRepository
import javax.inject.Inject

class GetRecentRecordsUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    /**
     * 最近记录分页数据源，供 ViewModel 的 Pager 使用。
     * 每页大小与预取距离由 PagingConfig 控制，Room 负责 LIMIT/OFFSET 查询。
     */
    fun pagingSource(): PagingSource<Int, RecentRecord> =
        transactionRepository.recentRecordsPagingSource()
}
