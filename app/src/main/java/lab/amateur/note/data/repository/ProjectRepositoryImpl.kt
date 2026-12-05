package lab.amateur.note.data.repository

import androidx.room.withTransaction
import lab.amateur.note.data.local.NiceNoteDatabase
import lab.amateur.note.data.local.dao.ProjectDao
import lab.amateur.note.data.local.defaultProjects
import lab.amateur.note.data.local.entity.toDomain
import lab.amateur.note.domain.model.Project
import lab.amateur.note.domain.repository.ProjectRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class ProjectRepositoryImpl @Inject constructor(
    private val projectDao: ProjectDao,
    private val database: NiceNoteDatabase,
) : ProjectRepository {

    override fun observeProjects(): Flow<List<Project>> =
        projectDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun ensureDefaultProjects() {
        database.withTransaction {
            if (projectDao.count() == 0) {
                projectDao.insertAll(defaultProjects)
            }
        }
    }
}
