package lab.amateur.note.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import lab.amateur.note.domain.model.Project

/**
 * projects 表：小类（项目）隶属于 sub_categories 大类。
 * 转账、借贷等非收支交易组的 project_id 为 null。
 */
@Entity(
    tableName = "projects",
    foreignKeys = [
        ForeignKey(
            entity = SubCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["sub_category_id"],
        ),
    ],
    indices = [
        Index(value = ["sub_category_id"], name = "idx_project_sub_category"),
    ],
)
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "sub_category_id") val subCategoryId: String,
    @ColumnInfo(defaultValue = "1") val enabled: Boolean,
)

fun ProjectEntity.toDomain(): Project = Project(
    id = id,
    name = name,
    subCategoryId = subCategoryId,
    enabled = enabled,
)
