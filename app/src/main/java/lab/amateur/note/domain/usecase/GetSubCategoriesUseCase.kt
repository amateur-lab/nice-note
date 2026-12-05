package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.SubCategory
import lab.amateur.note.domain.repository.SubCategoryRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetSubCategoriesUseCase @Inject constructor(
    private val subCategoryRepository: SubCategoryRepository,
) {

    operator fun invoke(): Flow<List<SubCategory>> =
        subCategoryRepository.observeSubCategories()
}
