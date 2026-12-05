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

    /** v2 备份恢复前清空项目；必须先于分类删除。 */
    @Query("DELETE FROM projects")
    suspend fun deleteAll(): Int
}
