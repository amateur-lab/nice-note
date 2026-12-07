package lab.amateur.note.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import lab.amateur.note.data.local.entity.SubCategoryEntity
import lab.amateur.note.domain.model.SubCategoryType
import kotlinx.coroutines.flow.Flow

@Dao
interface SubCategoryDao {

    /**
     * 按类型分组、组内按创建顺序展示；rowid 仅用于排序，不落领域模型。
     */
    @Query("SELECT * FROM sub_categories ORDER BY type ASC, rowid ASC")
    fun observeAll(): Flow<List<SubCategoryEntity>>

    @Query("SELECT * FROM sub_categories ORDER BY type ASC, rowid ASC")
    suspend fun getAll(): List<SubCategoryEntity>

    @Query("SELECT * FROM sub_categories WHERE id = :id")
    suspend fun getById(id: String): SubCategoryEntity?

    /** 补种默认分类前按名称查重（同一收支类型内名称唯一）。 */
    @Query("SELECT * FROM sub_categories WHERE type = :type AND name = :name LIMIT 1")
    suspend fun getByTypeAndName(type: SubCategoryType, name: String): SubCategoryEntity?

    @Query("SELECT COUNT(*) FROM sub_categories")
    suspend fun count(): Int

    /**
     * 同类型内名称查重；[excludeId] 非空时排除当前分类自身（重命名场景）。
     */
    @Query(
        """
        SELECT COUNT(*) FROM sub_categories
        WHERE type = :type
          AND name = :name
          AND (:excludeId IS NULL OR id != :excludeId)
        """,
    )
    suspend fun countByTypeAndName(
        type: SubCategoryType,
        name: String,
        excludeId: String?,
    ): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SubCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: SubCategoryEntity)

    @Query("UPDATE sub_categories SET name = :name, enabled = :enabled WHERE id = :id")
    suspend fun update(id: String, name: String, enabled: Boolean): Int

    /** 物理删除分类；调用方须先确认无交易组引用并删除其下细项。 */
    @Query("DELETE FROM sub_categories WHERE id = :id")
    suspend fun deleteById(id: String): Int

    /** v2 备份恢复前清空分类；项目需先删除。 */
    @Query("DELETE FROM sub_categories")
    suspend fun deleteAll(): Int
}
