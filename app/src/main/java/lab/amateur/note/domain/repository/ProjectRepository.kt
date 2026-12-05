package lab.amateur.note.domain.repository

import lab.amateur.note.domain.model.Project
import kotlinx.coroutines.flow.Flow

interface ProjectRepository {

    fun observeProjects(): Flow<List<Project>>

    /**
     * 首次启动补种默认小类；表非空时不做任何事。
     */
    suspend fun ensureDefaultProjects()
}
