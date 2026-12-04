package com.nicenote.data.repository

import androidx.room.withTransaction
import com.nicenote.data.local.NiceNoteDatabase
import com.nicenote.data.local.dao.ProjectDao
import com.nicenote.data.local.defaultProjects
import com.nicenote.data.local.entity.toDomain
import com.nicenote.domain.model.Project
import com.nicenote.domain.repository.ProjectRepository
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
