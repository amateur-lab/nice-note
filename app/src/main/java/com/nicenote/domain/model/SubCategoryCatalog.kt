package com.nicenote.domain.model

/**
 * 分类管理切片接入 sub_categories 表前的临时目录；id 保持稳定，便于后续迁移。
 * CSV 导出按“原始 id(显示名)”输出，显示名映射缺失时仅输出原始 id。
 */
data class SubCategoryOption(val id: String, val label: String)

val expenseSubCategories = listOf(
    SubCategoryOption(id = "food", label = "饮食"),
    SubCategoryOption(id = "transport", label = "交通"),
    SubCategoryOption(id = "shopping", label = "购物"),
    SubCategoryOption(id = "other_expense", label = "其他"),
)

val incomeSubCategories = listOf(
    SubCategoryOption(id = "salary", label = "工资"),
    SubCategoryOption(id = "bonus", label = "奖金"),
    SubCategoryOption(id = "other_income", label = "其他"),
)

fun subCategoryLabel(id: String?): String? {
    if (id == null) return null
    return (expenseSubCategories + incomeSubCategories)
        .firstOrNull { it.id == id }
        ?.label
}
