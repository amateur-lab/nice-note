package lab.amateur.note.domain.usecase

import androidx.paging.PagingSource
import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import androidx.paging.PagingState
import lab.amateur.note.domain.model.RecentRecord

/**
 * 单元测试用空分页源：测试只关心写操作，不读取最近记录。
 */
internal fun emptyRecentRecordsPagingSource(): PagingSource<Int, RecentRecord> =
    object : PagingSource<Int, RecentRecord>() {
        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, RecentRecord> =
            LoadResult.Page(data = emptyList(), prevKey = null, nextKey = null)

        override fun getRefreshKey(state: PagingState<Int, RecentRecord>): Int? = null
    }
