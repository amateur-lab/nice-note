package lab.amateur.note.domain.repository

/**
 * 首次补种状态，由 DataStore 持久化。
 * 标记为 true 后，即使分类/细项被全部删除，冷启动也不会再次补种默认数据。
 */
interface SeedStateRepository {

    suspend fun hasSeededDefaultData(): Boolean

    suspend fun markDefaultDataSeeded()
}
