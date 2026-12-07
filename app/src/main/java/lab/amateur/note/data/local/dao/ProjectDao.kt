package lab.amateur.note.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import lab.amateur.note.data.local.entity.ProjectEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {

    @Query("SELECT * FROM projects ORDER BY sub_category_id ASC, rowid ASC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY sub_category_id ASC, rowid ASC")
    suspend fun getAll(): List<ProjectEntity>

    @Query("SELECT COUNT(*) FROM projects")
    suspend fun count(): Int

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getById(id: String): ProjectEntity?

    /** 删除分类时读取其下全部细项，用于逐项做引用校验。 */
    @Query("SELECT * FROM projects WHERE sub_category_id = :subCategoryId")
    suspend fun getBySubCategoryId(subCategoryId: String): List<ProjectEntity>

    /** 补种默认细项前按所属分类 + 名称查重。 */
    @Query(
        """
        SELECT * FROM projects
        WHERE sub_category_id = :subCategoryId AND name = :name
        LIMIT 1
        """,
    )
    suspend fun getBySubCategoryAndName(
        subCategoryId: String,
        name: String,
    ): ProjectEntity?

    /**
     * 同一分类下细项名称查重；[excludeId] 非空时排除当前细项自身（重命名场景）。
     */
    @Query(
        """
        SELECT COUNT(*) FROM projects
        WHERE sub_category_id = :subCategoryId
          AND name = :name
          AND (:excludeId IS NULL OR id != :excludeId)
        """,
    )
    suspend fun countBySubCategoryAndName(
        subCategoryId: String,
        name: String,
        excludeId: String?,
    ): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<ProjectEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: ProjectEntity)

    @Query("UPDATE projects SET name = :name, enabled = :enabled WHERE id = :id")
    suspend fun update(id: String, name: String, enabled: Boolean): Int

    /** 物理删除细项；调用方须先确认无交易组引用。 */
    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String): Int

    /** 物理删除分类下全部细项；调用前须逐项确认无交易组引用。 */
    @Query("DELETE FROM projects WHERE sub_category_id = :subCategoryId")
    suspend fun deleteBySubCategoryId(subCategoryId: String): Int

    /** v2 备份恢复前清空项目；必须先于分类删除。 */
    @Query("DELETE FROM projects")
    suspend fun deleteAll(): Int
}
