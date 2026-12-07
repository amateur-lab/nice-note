package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.repository.SeedStateRepository
import lab.amateur.note.domain.repository.SubCategoryRepository
import javax.inject.Inject

/**
 * 首次安装补种默认分类与细项。
 *
 * 由 DataStore 的 has_seeded_default_data 标记保证只执行一次：
 * 补种成功后写入标记，之后即使用户删除全部分类/细项，冷启动也不会重复补种。
 * 已有账本（分类/细项表非空）会跳过写入，仅补写标记。
 */
class SeedDefaultDataUseCase @Inject constructor(
    private val seedStateRepository: SeedStateRepository,
    private val subCategoryRepository: SubCategoryRepository,
) {

    suspend operator fun invoke() {
        if (seedStateRepository.hasSeededDefaultData()) return
        subCategoryRepository.ensureDefaultData()
        seedStateRepository.markDefaultDataSeeded()
    }
}
