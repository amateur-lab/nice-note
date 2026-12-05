package lab.amateur.note.domain.model

/**
 * 用户可自定义的分类（requirements.md FR-05 的“类型”）。
 * 分类按收入/支出分组；停用后历史记录仍可展示，但记账表单不可再选。
 */
data class SubCategory(
    val id: String,
    val name: String,
    val type: SubCategoryType,
    val enabled: Boolean,
)

enum class SubCategoryType {
    INCOME,
    EXPENSE,
}
