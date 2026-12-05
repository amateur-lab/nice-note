package lab.amateur.note.domain.model

/**
 * 用户可自定义的小类（requirements.md FR-05 的“项目”），隶属于某个分类（大类）。
 * 停用后历史记录仍可展示，但记账表单不可再选。
 */
data class Project(
    val id: String,
    val name: String,
    val subCategoryId: String,
    val enabled: Boolean,
)

/**
 * 分类编辑器提交的细项草稿；[id] 为 null 表示新增。
 */
data class ProjectDraft(
    val id: String?,
    val name: String,
    val enabled: Boolean,
)
