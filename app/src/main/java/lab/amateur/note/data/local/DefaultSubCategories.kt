package lab.amateur.note.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import lab.amateur.note.data.local.entity.SubCategoryEntity
import lab.amateur.note.domain.model.SubCategoryType

/**
 * 历史迁移 3→4 专用默认分类；首次安装的最终定稿版默认分类见
 * DefaultCategorySeeds.kt。id 沿用旧版写死目录的稳定值，保证升级后历史
 * transfer_groups.sub_category_id 仍能解析出名称。迁移发布后不得修改本列表。
 */
val defaultSubCategories: List<SubCategoryEntity> = listOf(
    SubCategoryEntity(id = "food", name = "饮食", type = SubCategoryType.EXPENSE, enabled = true),
    SubCategoryEntity(
        id = "transport",
        name = "交通",
        type = SubCategoryType.EXPENSE,
        enabled = true,
    ),
    SubCategoryEntity(
        id = "shopping",
        name = "购物",
        type = SubCategoryType.EXPENSE,
        enabled = true,
    ),
    SubCategoryEntity(
        id = "other_expense",
        name = "其他",
        type = SubCategoryType.EXPENSE,
        enabled = true,
    ),
    SubCategoryEntity(id = "salary", name = "工资", type = SubCategoryType.INCOME, enabled = true),
    SubCategoryEntity(id = "bonus", name = "奖金", type = SubCategoryType.INCOME, enabled = true),
    SubCategoryEntity(
        id = "other_income",
        name = "其他",
        type = SubCategoryType.INCOME,
        enabled = true,
    ),
)

/**
 * 迁移 3 -> 4 在新建表后补种默认分类；INSERT OR IGNORE 保证可重复执行。
 */
fun insertDefaultSubCategories(db: SupportSQLiteDatabase) {
    defaultSubCategories.forEach { item ->
        db.execSQL(
            "INSERT OR IGNORE INTO `sub_categories` (`id`, `name`, `type`, `enabled`) " +
                "VALUES (?, ?, ?, ?)",
            arrayOf<Any?>(item.id, item.name, item.type.name, if (item.enabled) 1 else 0),
        )
    }
}
