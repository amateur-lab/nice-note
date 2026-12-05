package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.repository.SubCategoryRepository
import javax.inject.Inject

/**
 * 新建数据库时补种内置分类；迁移 3 -> 4 已补种过的数据库不会重复写入。
 */
class SeedDefaultSubCategoriesUseCase @Inject constructor(
    private val subCategoryRepository: SubCategoryRepository,
) {

    suspend operator fun invoke() {
        subCategoryRepository.ensureDefaultSubCategories()
    }
}
