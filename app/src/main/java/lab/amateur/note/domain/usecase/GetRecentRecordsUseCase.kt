package lab.amateur.note.domain.usecase

import androidx.paging.PagingSource
import lab.amateur.note.domain.model.RecentRecord
import lab.amateur.note.domain.repository.TransactionRepository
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
