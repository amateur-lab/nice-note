package lab.amateur.note.data.paging

import androidx.paging.PagingSource
import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import androidx.paging.PagingState

/**
 * 将底层 PagingSource 的页内元素逐页映射为领域模型的包装器。
 *
 * Paging 3 的 map 变换位于 PagingData 层，但 Pager 需要直接消费领域模型的
 * PagingSource。这里在数据层做映射，既保持 Pager 位于 ViewModel，
 * 又不把 Room 查询投影暴露给上层。Key 原样透传，分页顺序不变。
 */
internal class MappingPagingSource<Value : Any, NewValue : Any>(
    private val source: PagingSource<Int, Value>,
    private val transform: (Value) -> NewValue,
) : PagingSource<Int, NewValue>() {

    // Room 查询失效（表变更）时，同步让包装后的数据源失效，触发 Pager 重新加载。
    private val onSourceInvalidated: () -> Unit = { invalidate() }

    init {
        source.registerInvalidatedCallback(onSourceInvalidated)
        // 包装源被外部失效（刷新/取消）时同步失效底层 Room 源，释放其失效监听任务。
        // PagingSource.invalidate 是幂等的，回调只会触发一次，不会递归。
        registerInvalidatedCallback { source.invalidate() }
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, NewValue> =
        when (val result = source.load(params)) {
            is LoadResult.Page -> LoadResult.Page(
                data = result.data.map(transform),
                prevKey = result.prevKey,
                nextKey = result.nextKey,
                itemsBefore = result.itemsBefore,
                itemsAfter = result.itemsAfter,
            )

            is LoadResult.Error -> LoadResult.Error(result.throwable)
            is LoadResult.Invalid -> LoadResult.Invalid<Int, NewValue>()
        }

    /**
     * 与 Room 内建 LimitOffsetPagingSource 相同的刷新锚点算法：
     * Key 是偏移量，失效重载时以 anchorPosition 为中心加载，
     * 保证用户停留在原位置附近。返回 null 时从第一页重新加载。
     */
    override fun getRefreshKey(state: PagingState<Int, NewValue>): Int? {
        val anchorPosition = state.anchorPosition ?: return null
        return maxOf(0, anchorPosition - state.config.initialLoadSize / 2)
    }
}
