package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.ProjectDraft
import lab.amateur.note.domain.model.SubCategoryType
import lab.amateur.note.domain.repository.SubCategoryRepository
import javax.inject.Inject

class SaveSubCategoryUseCase @Inject constructor(
    private val subCategoryRepository: SubCategoryRepository,
) {

    suspend operator fun invoke(
        id: String?,
        name: String,
        type: SubCategoryType,
        enabled: Boolean,
        projects: List<ProjectDraft> = emptyList(),
    ) {
        require(name.isNotBlank()) { "分类名称不能为空" }
        subCategoryRepository.saveSubCategory(id, name, type, enabled, projects)
    }
}
