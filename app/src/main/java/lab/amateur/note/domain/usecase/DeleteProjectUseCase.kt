package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.repository.ProjectRepository
import javax.inject.Inject

class DeleteProjectUseCase @Inject constructor(
    private val projectRepository: ProjectRepository,
) {

    /**
     * 物理删除细项。
     *
     * @return false 表示该细项已被历史流水引用，未删除。
     */
    suspend operator fun invoke(id: String): Boolean =
        projectRepository.deleteProject(id)
}
