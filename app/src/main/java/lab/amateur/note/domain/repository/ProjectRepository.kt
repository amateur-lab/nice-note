package lab.amateur.note.domain.repository

import lab.amateur.note.domain.model.Project
import kotlinx.coroutines.flow.Flow

interface ProjectRepository {

    fun observeProjects(): Flow<List<Project>>

    /**
     * 首次启动补种默认小类；表非空时不做任何事。
     */
    suspend fun ensureDefaultProjects()

    /**
     * 物理删除细项。有交易组通过 project_id 引用该细项时返回 false，不删除。
     * 校验与删除在同一事务内完成。
     */
    suspend fun deleteProject(id: String): Boolean
}
