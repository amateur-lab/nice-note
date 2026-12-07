package lab.amateur.note.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import lab.amateur.note.data.local.entity.ProjectEntity

/**
 * 历史迁移 3→4 专用默认小类（项目）；首次安装的细项见 DefaultCategorySeeds.kt。
 * id 稳定，便于后续 Excel 导入按名称/大类匹配时复用。
 * 小类隶属于 sub_categories 表中的历史默认分类。迁移发布后不得修改本列表。
 */
val defaultProjects: List<ProjectEntity> = listOf(
    ProjectEntity(id = "food_fruit", name = "水果", subCategoryId = "food", enabled = true),
    ProjectEntity(id = "food_meal", name = "正餐", subCategoryId = "food", enabled = true),
    ProjectEntity(
        id = "transport_metro",
        name = "地铁",
        subCategoryId = "transport",
        enabled = true,
    ),
    ProjectEntity(
        id = "transport_taxi",
        name = "打车",
        subCategoryId = "transport",
        enabled = true,
    ),
    ProjectEntity(
        id = "shopping_daily",
        name = "日用品",
        subCategoryId = "shopping",
        enabled = true,
    ),
    ProjectEntity(
        id = "shopping_clothes",
        name = "服饰",
        subCategoryId = "shopping",
        enabled = true,
    ),
    ProjectEntity(
        id = "other_expense_general",
        name = "其他",
        subCategoryId = "other_expense",
        enabled = true,
    ),
    ProjectEntity(
        id = "salary_monthly",
        name = "月薪",
        subCategoryId = "salary",
        enabled = true,
    ),
    ProjectEntity(
        id = "bonus_annual",
        name = "年终奖",
        subCategoryId = "bonus",
        enabled = true,
    ),
    ProjectEntity(
        id = "other_income_general",
        name = "其他",
        subCategoryId = "other_income",
        enabled = true,
    ),
)

/**
 * 迁移 3 -> 4 在新建表并补种分类后写入默认小类；INSERT OR IGNORE 保证可重复执行。
 */
fun insertDefaultProjects(db: SupportSQLiteDatabase) {
    defaultProjects.forEach { item ->
        db.execSQL(
            "INSERT OR IGNORE INTO `projects` " +
                "(`id`, `name`, `sub_category_id`, `enabled`) VALUES (?, ?, ?, ?)",
            arrayOf<Any?>(item.id, item.name, item.subCategoryId, if (item.enabled) 1 else 0),
        )
    }
}
