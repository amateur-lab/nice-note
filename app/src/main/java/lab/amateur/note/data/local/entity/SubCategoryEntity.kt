package lab.amateur.note.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import lab.amateur.note.domain.model.SubCategory
import lab.amateur.note.domain.model.SubCategoryType

/**
 * sub_categories 表（requirements.md FR-05）：
 * 用户可自定义分类；停用只影响新记账可选范围，历史交易组保留 sub_category_id。
 */
@Entity(
    tableName = "sub_categories",
    indices = [
        Index(value = ["type", "enabled"], name = "idx_sub_category_type_enabled"),
    ],
)
data class SubCategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: SubCategoryType,
    @ColumnInfo(defaultValue = "1") val enabled: Boolean,
)

fun SubCategoryEntity.toDomain(): SubCategory = SubCategory(
    id = id,
    name = name,
    type = type,
    enabled = enabled,
)

fun SubCategory.toEntity(): SubCategoryEntity = SubCategoryEntity(
    id = id,
    name = name,
    type = type,
    enabled = enabled,
)
