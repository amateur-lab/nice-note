package lab.amateur.note.presentation.category

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import lab.amateur.note.R
import lab.amateur.note.domain.exception.DuplicateProjectNameException
import lab.amateur.note.domain.exception.DuplicateSubCategoryNameException
import lab.amateur.note.domain.model.Project
import lab.amateur.note.domain.model.ProjectDraft
import lab.amateur.note.domain.model.SubCategory
import lab.amateur.note.domain.model.SubCategoryType
import lab.amateur.note.domain.usecase.DeleteProjectUseCase
import lab.amateur.note.domain.usecase.DeleteSubCategoryUseCase
import lab.amateur.note.domain.usecase.GetProjectsUseCase
import lab.amateur.note.domain.usecase.GetSubCategoriesUseCase
import lab.amateur.note.domain.usecase.SaveSubCategoryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 分类编辑器中的细项草稿。id 为 null 表示新增；已有细项只能改名、停用，
 * 或在其无历史流水引用时物理删除。
 */
data class ProjectEditorState(
    val id: String? = null,
    val name: String = "",
    val enabled: Boolean = true,
)

data class CategoryEditorState(
    val categoryId: String? = null,
    val type: SubCategoryType = SubCategoryType.EXPENSE,
    val name: String = "",
    val enabled: Boolean = true,
    val projects: List<ProjectEditorState> = emptyList(),
)

data class CategoryManagementUiState(
    val isLoading: Boolean = true,
    val categories: List<SubCategory> = emptyList(),
    val projects: List<Project> = emptyList(),
    val editor: CategoryEditorState? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    /** 一次性 Toast 文案资源；消费后清空。 */
    val messageRes: Int? = null,
    /** 已确认存在历史流水引用的分类 id，删除按钮置灰。 */
    val blockedCategoryDeleteIds: Set<String> = emptySet(),
    /** 已确认存在历史流水引用的细项 id，删除按钮置灰。 */
    val blockedProjectDeleteIds: Set<String> = emptySet(),
)

private data class CategoryManagementActionState(
    val editor: CategoryEditorState? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val messageRes: Int? = null,
    val blockedCategoryDeleteIds: Set<String> = emptySet(),
    val blockedProjectDeleteIds: Set<String> = emptySet(),
)

@HiltViewModel
class CategoryManagementViewModel @Inject constructor(
    getSubCategories: GetSubCategoriesUseCase,
    getProjects: GetProjectsUseCase,
    private val saveSubCategory: SaveSubCategoryUseCase,
    private val deleteSubCategoryUseCase: DeleteSubCategoryUseCase,
    private val deleteProjectUseCase: DeleteProjectUseCase,
) : ViewModel() {

    private val actionState = MutableStateFlow(CategoryManagementActionState())

    val uiState: StateFlow<CategoryManagementUiState> = combine(
        getSubCategories(),
        getProjects(),
        actionState,
    ) { categories, projects, action ->
        CategoryManagementUiState(
            isLoading = false,
            categories = categories,
            projects = projects,
            editor = action.editor,
            isSaving = action.isSaving,
            errorMessage = action.errorMessage,
            messageRes = action.messageRes,
            blockedCategoryDeleteIds = action.blockedCategoryDeleteIds,
            blockedProjectDeleteIds = action.blockedProjectDeleteIds,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CategoryManagementUiState(),
    )

    fun openAdd(type: SubCategoryType) {
        actionState.update {
            it.copy(
                editor = CategoryEditorState(type = type),
                errorMessage = null,
            )
        }
    }

    fun openEdit(category: SubCategory) {
        val categoryProjects = uiState.value.projects
            .filter { it.subCategoryId == category.id }
            .map { project ->
                ProjectEditorState(
                    id = project.id,
                    name = project.name,
                    enabled = project.enabled,
                )
            }
        actionState.update {
            it.copy(
                editor = CategoryEditorState(
                    categoryId = category.id,
                    type = category.type,
                    name = category.name,
                    enabled = category.enabled,
                    projects = categoryProjects,
                ),
                errorMessage = null,
            )
        }
    }

    fun onNameChange(name: String) {
        actionState.update { state ->
            state.copy(
                editor = state.editor?.copy(name = name),
                errorMessage = null,
            )
        }
    }

    fun onEnabledChange(enabled: Boolean) {
        actionState.update { state ->
            state.copy(editor = state.editor?.copy(enabled = enabled))
        }
    }

    fun onProjectNameChange(index: Int, name: String) {
        updateProject(index) { it.copy(name = name) }
        actionState.update { it.copy(errorMessage = null) }
    }

    fun onProjectEnabledChange(index: Int, enabled: Boolean) {
        updateProject(index) { it.copy(enabled = enabled) }
    }

    fun addProjectRow() {
        actionState.update { state ->
            val editor = state.editor ?: return@update state
            state.copy(
                editor = editor.copy(projects = editor.projects + ProjectEditorState()),
                errorMessage = null,
            )
        }
    }

    fun removeProjectRow(index: Int) {
        actionState.update { state ->
            val editor = state.editor ?: return@update state
            val target = editor.projects.getOrNull(index) ?: return@update state
            // 已有细项走带引用校验的删除流程；这里只移除本次新增的草稿行。
            if (target.id != null) return@update state
            state.copy(
                editor = editor.copy(
                    projects = editor.projects.filterIndexed { i, _ -> i != index },
                ),
                errorMessage = null,
            )
        }
    }

    private fun updateProject(
        index: Int,
        transform: (ProjectEditorState) -> ProjectEditorState,
    ) {
        actionState.update { state ->
            val editor = state.editor ?: return@update state
            if (index !in editor.projects.indices) return@update state
            state.copy(
                editor = editor.copy(
                    projects = editor.projects.mapIndexed { i, project ->
                        if (i == index) transform(project) else project
                    },
                ),
            )
        }
    }

    fun dismissEditor() {
        if (actionState.value.isSaving) return
        actionState.update { it.copy(editor = null, errorMessage = null) }
    }

    fun saveEditor() {
        val editor = actionState.value.editor ?: return
        if (actionState.value.isSaving) return

        // 已有细项不允许留空；本次新增的空行则直接忽略。
        if (editor.projects.any { it.id != null && it.name.isBlank() }) {
            actionState.update { it.copy(errorMessage = "细项名称不能为空") }
            return
        }
        val projectDrafts = editor.projects.mapNotNull { project ->
            when {
                project.id == null && project.name.isBlank() -> null
                else -> ProjectDraft(
                    id = project.id,
                    name = project.name.trim(),
                    enabled = project.enabled,
                )
            }
        }

        viewModelScope.launch {
            actionState.update { it.copy(isSaving = true, errorMessage = null) }
            try {
                saveSubCategory(
                    id = editor.categoryId,
                    name = editor.name,
                    type = editor.type,
                    enabled = editor.enabled,
                    projects = projectDrafts,
                )
                actionState.update {
                    it.copy(isSaving = false, editor = null, errorMessage = null)
                }
            } catch (e: DuplicateSubCategoryNameException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = "分类名称已存在")
                }
            } catch (e: DuplicateProjectNameException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = "细项名称已存在")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = e.message ?: "保存失败，请重试")
                }
            } catch (_: Exception) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = "保存失败，请重试")
                }
            }
        }
    }

    /**
     * 物理删除分类（含其下无引用的细项）。
     * 存在历史流水引用时不删除，Toast 提示并把该行删除按钮置灰。
     */
    fun deleteCategory(category: SubCategory) {
        if (actionState.value.isSaving) return
        viewModelScope.launch {
            actionState.update { it.copy(isSaving = true, errorMessage = null) }
            try {
                val deleted = deleteSubCategoryUseCase(category.id)
                actionState.update { state ->
                    if (deleted) {
                        state.copy(isSaving = false)
                    } else {
                        state.copy(
                            isSaving = false,
                            blockedCategoryDeleteIds =
                                state.blockedCategoryDeleteIds + category.id,
                            messageRes = R.string.category_delete_blocked,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                actionState.update {
                    it.copy(isSaving = false, messageRes = R.string.category_delete_failed)
                }
            }
        }
    }

    /**
     * 物理删除细项。存在历史流水引用时不删除，Toast 提示并把删除按钮置灰。
     * 删除成功后同步从编辑器中移除该细项，避免保存编辑器时引用已删除数据。
     */
    fun deleteProject(projectId: String) {
        if (actionState.value.isSaving) return
        viewModelScope.launch {
            actionState.update { it.copy(isSaving = true, errorMessage = null) }
            try {
                val deleted = deleteProjectUseCase(projectId)
                actionState.update { state ->
                    if (deleted) {
                        val editor = state.editor
                        state.copy(
                            isSaving = false,
                            editor = editor?.let {
                                it.copy(
                                    projects = it.projects.filterNot { project ->
                                        project.id == projectId
                                    },
                                )
                            },
                        )
                    } else {
                        state.copy(
                            isSaving = false,
                            blockedProjectDeleteIds =
                                state.blockedProjectDeleteIds + projectId,
                            messageRes = R.string.category_project_delete_blocked,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                actionState.update {
                    it.copy(isSaving = false, messageRes = R.string.category_delete_failed)
                }
            }
        }
    }

    /** Toast 展示后清空一次性消息，避免重组或旋转屏幕时重复弹出。 */
    fun consumeMessage() {
        actionState.update { it.copy(messageRes = null) }
    }

    /**
     * 分类行内快速启停；不传细项列表，已有细项保持不变。
     */
    fun setEnabled(category: SubCategory, enabled: Boolean) {
        if (actionState.value.isSaving) return
        viewModelScope.launch {
            actionState.update { it.copy(isSaving = true, errorMessage = null) }
            try {
                saveSubCategory(
                    id = category.id,
                    name = category.name,
                    type = category.type,
                    enabled = enabled,
                )
                actionState.update { it.copy(isSaving = false) }
            } catch (e: DuplicateSubCategoryNameException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = "分类名称已存在")
                }
            } catch (e: DuplicateProjectNameException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = "细项名称已存在")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = e.message ?: "保存失败，请重试")
                }
            } catch (_: Exception) {
                actionState.update {
                    it.copy(isSaving = false, errorMessage = "保存失败，请重试")
                }
            }
        }
    }
}
