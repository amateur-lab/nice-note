package lab.amateur.note.data.repository

import androidx.room.withTransaction
import lab.amateur.note.data.local.NiceNoteDatabase
import lab.amateur.note.data.local.dao.ProjectDao
import lab.amateur.note.data.local.dao.SubCategoryDao
import lab.amateur.note.data.local.dao.TransferGroupDao
import lab.amateur.note.data.local.defaultCategorySeeds
import lab.amateur.note.data.local.entity.ProjectEntity
import lab.amateur.note.data.local.entity.SubCategoryEntity
import lab.amateur.note.data.local.entity.toDomain
import lab.amateur.note.domain.exception.DuplicateProjectNameException
import lab.amateur.note.domain.exception.DuplicateSubCategoryNameException
import lab.amateur.note.domain.model.ProjectDraft
import lab.amateur.note.domain.model.SubCategory
import lab.amateur.note.domain.model.SubCategoryType
import lab.amateur.note.domain.repository.SubCategoryRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SubCategoryRepositoryImpl @Inject constructor(
    private val subCategoryDao: SubCategoryDao,
    private val projectDao: ProjectDao,
    private val transferGroupDao: TransferGroupDao,
    private val database: NiceNoteDatabase,
) : SubCategoryRepository {

    override fun observeSubCategories(): Flow<List<SubCategory>> =
        subCategoryDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun ensureDefaultData() {
        database.withTransaction {
            // 首次安装判定：分类与细项表均为空。已有账本（例如从旧版本升级）不追加默认数据，
            // 避免在用户数据中混入新默认分类；删除所有分类后的冷启动由 DataStore 标记拦截。
            if (subCategoryDao.count() > 0 || projectDao.count() > 0) {
                return@withTransaction
            }

            // 插入前逐项按名称查重；即使补种被重复触发也不会产生重复分类/细项。
            defaultCategorySeeds.forEach { seed ->
                val existing = subCategoryDao.getByTypeAndName(seed.type, seed.name)
                val categoryId = existing?.id ?: UUID.randomUUID().toString().also { newId ->
                    subCategoryDao.insert(
                        SubCategoryEntity(
                            id = newId,
                            name = seed.name,
                            type = seed.type,
                            enabled = true,
                        ),
                    )
                }
                seed.projectNames.forEach { projectName ->
                    if (projectDao.getBySubCategoryAndName(categoryId, projectName) == null) {
                        projectDao.insert(
                            ProjectEntity(
                                id = UUID.randomUUID().toString(),
                                name = projectName,
                                subCategoryId = categoryId,
                                enabled = true,
                            ),
                        )
                    }
                }
            }
        }
    }

    override suspend fun saveSubCategory(
        id: String?,
        name: String,
        type: SubCategoryType,
        enabled: Boolean,
        projects: List<ProjectDraft>,
    ) {
        database.withTransaction {
            val trimmed = name.trim()
            require(trimmed.isNotEmpty()) { "分类名称不能为空" }

            val categoryId = if (id == null) {
                if (subCategoryDao.countByTypeAndName(type, trimmed, null) > 0) {
                    throw DuplicateSubCategoryNameException(trimmed)
                }
                val newId = UUID.randomUUID().toString()
                subCategoryDao.insert(
                    SubCategoryEntity(
                        id = newId,
                        name = trimmed,
                        type = type,
                        enabled = true,
                    ),
                )
                newId
            } else {
                val existing = subCategoryDao.getById(id)
                    ?: throw IllegalArgumentException("分类不存在")
                if (subCategoryDao.countByTypeAndName(existing.type, trimmed, id) > 0) {
                    throw DuplicateSubCategoryNameException(trimmed)
                }
                val updated = subCategoryDao.update(id, trimmed, enabled)
                check(updated == 1) { "分类不存在" }
                id
            }

            saveProjects(categoryId = categoryId, drafts = projects)
        }
    }

    override suspend fun deleteSubCategory(id: String): Boolean =
        database.withTransaction {
            // 分类被历史流水引用时整笔拒绝。
            if (transferGroupDao.countBySubCategoryId(id) > 0) {
                return@withTransaction false
            }
            // 细项也可能被单独引用（例如旧数据中分类字段为空）；存在引用则不动任何数据。
            val projects = projectDao.getBySubCategoryId(id)
            val projectReferenced = projects.any { project ->
                transferGroupDao.countByProjectId(project.id) > 0
            }
            if (projectReferenced) {
                return@withTransaction false
            }
            projectDao.deleteBySubCategoryId(id)
            val deleted = subCategoryDao.deleteById(id)
            check(deleted == 1) { "分类不存在" }
            true
        }

    private suspend fun saveProjects(
        categoryId: String,
        drafts: List<ProjectDraft>,
    ) {
        val seenNames = mutableSetOf<String>()
        drafts.forEach { draft ->
            val projectName = draft.name.trim()
            require(projectName.isNotEmpty()) { "细项名称不能为空" }
            if (!seenNames.add(projectName)) {
                throw DuplicateProjectNameException(projectName)
            }

            if (draft.id == null) {
                if (projectDao.countBySubCategoryAndName(categoryId, projectName, null) > 0) {
                    throw DuplicateProjectNameException(projectName)
                }
                projectDao.insert(
                    ProjectEntity(
                        id = UUID.randomUUID().toString(),
                        name = projectName,
                        subCategoryId = categoryId,
                        enabled = draft.enabled,
                    ),
                )
            } else {
                val existing = projectDao.getById(draft.id)
                    ?: throw IllegalArgumentException("细项不存在")
                require(existing.subCategoryId == categoryId) { "细项不属于该分类" }
                if (projectDao.countBySubCategoryAndName(
                        categoryId,
                        projectName,
                        draft.id,
                    ) > 0
                ) {
                    throw DuplicateProjectNameException(projectName)
                }
                val updated = projectDao.update(draft.id, projectName, draft.enabled)
                check(updated == 1) { "细项不存在" }
            }
        }
    }
}
