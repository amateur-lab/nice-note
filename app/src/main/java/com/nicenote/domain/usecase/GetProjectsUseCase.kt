package com.nicenote.domain.usecase

import com.nicenote.domain.model.Project
import com.nicenote.domain.repository.ProjectRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetProjectsUseCase @Inject constructor(
    private val projectRepository: ProjectRepository,
) {

    operator fun invoke(): Flow<List<Project>> = projectRepository.observeProjects()
}
