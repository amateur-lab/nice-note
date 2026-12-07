package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.repository.SubCategoryRepository
import javax.inject.Inject

class DeleteSubCategoryUseCase @Inject constructor(
    private val subCategoryRepository: SubCategoryRepository,
) {

    /**
     * 物理删除分类及其下细项。
     *
     * @return false 表示分类或细项已被历史流水引用，未删除任何数据。
     */
    suspend operator fun invoke(id: String): Boolean =
        subCategoryRepository.deleteSubCategory(id)
}
