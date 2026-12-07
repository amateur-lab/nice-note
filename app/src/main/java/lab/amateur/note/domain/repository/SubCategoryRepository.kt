package lab.amateur.note.domain.repository

import lab.amateur.note.domain.model.ProjectDraft
import lab.amateur.note.domain.model.SubCategory
import lab.amateur.note.domain.model.SubCategoryType
import kotlinx.coroutines.flow.Flow

interface SubCategoryRepository {

    fun observeSubCategories(): Flow<List<SubCategory>>

    /**
     * 首次启动补种默认分类；表非空时不做任何事。
     */
    suspend fun ensureDefaultSubCategories()

    /**
     * 新增（[id] 为 null）或更新分类名称/启用状态，并在同一事务内保存细项草稿。
     * 同一收支类型下分类名称唯一，同一分类下细项名称唯一。
     * [projects] 中 id 为 null 的项新增，非 null 的项更新；未出现在列表中的已有细项保持不变。
     */
    suspend fun saveSubCategory(
        id: String?,
        name: String,
        type: SubCategoryType,
        enabled: Boolean,
        projects: List<ProjectDraft> = emptyList(),
    )

    /**
     * 物理删除分类及其下细项。
     * 分类本身或其任一细项被交易组引用时返回 false，且不删除任何数据；
     * 无引用时先级联删除细项，再删除分类。整个校验与删除在同一事务内完成。
     */
    suspend fun deleteSubCategory(id: String): Boolean
}
