package com.nicenote.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.nicenote.data.importer.CsvImportParser
import com.nicenote.data.importer.ImportEntry
import com.nicenote.data.importer.ImportGroup
import com.nicenote.data.importer.ParsedImport
import com.nicenote.data.local.NiceNoteDatabase
import com.nicenote.data.local.dao.AccountDao
import com.nicenote.data.local.dao.CounterpartyDao
import com.nicenote.data.local.dao.DebtDao
import com.nicenote.data.local.dao.LedgerEntryDao
import com.nicenote.data.local.dao.ProjectDao
import com.nicenote.data.local.dao.SubCategoryDao
import com.nicenote.data.local.dao.TransferGroupDao
import com.nicenote.data.local.entity.AccountEntity
import com.nicenote.data.local.entity.CounterpartyEntity
import com.nicenote.data.local.entity.DebtEntity
import com.nicenote.data.local.entity.LedgerEntryEntity
import com.nicenote.data.local.entity.ProjectEntity
import com.nicenote.data.local.entity.SubCategoryEntity
import com.nicenote.data.local.entity.TransferGroupEntity
import com.nicenote.domain.exception.ImportException
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.Category
import com.nicenote.domain.model.DebtDirection
import com.nicenote.domain.model.DebtStatus
import com.nicenote.domain.model.ImportSummary
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.SubCategoryType
import com.nicenote.domain.repository.ImportRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

/**
 * CSV 导入：整份文件在同一个 Room 事务内恢复，任何失败全部回滚。
 *
 * 设计要点：
 * - 仅支持空账本恢复，避免与已有流水的 balance_after 冲突；
 * - 账户/分类/项目/往来对象按名称去重，缺失时创建；
 * - 分录直接写入 CSV 的 balance_after，不走 TransactionManager 的余额校验；
 * - 债务按 timestamp 升序重放，借出/借入先建债务，收款/还款累加 settled_cents。
 */
class CsvImportRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: NiceNoteDatabase,
    private val accountDao: AccountDao,
    private val subCategoryDao: SubCategoryDao,
    private val projectDao: ProjectDao,
    private val counterpartyDao: CounterpartyDao,
    private val transferGroupDao: TransferGroupDao,
    private val ledgerEntryDao: LedgerEntryDao,
    private val debtDao: DebtDao,
) : ImportRepository {

    override suspend fun importCsv(
        uri: Uri,
        onProgress: (processedGroups: Int, totalGroups: Int) -> Unit,
    ): ImportSummary = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { input ->
            input.bufferedReader(Charsets.UTF_8).readText()
        } ?: throw ImportException("无法读取所选文件，请重新选择")

        val parsed = CsvImportParser.parse(text)

        database.withTransaction {
            ensureEmptyLedger()
            ImportSession(
                now = System.currentTimeMillis(),
                accountDao = accountDao,
                subCategoryDao = subCategoryDao,
                projectDao = projectDao,
                counterpartyDao = counterpartyDao,
                transferGroupDao = transferGroupDao,
                ledgerEntryDao = ledgerEntryDao,
                debtDao = debtDao,
            ).execute(parsed, onProgress)
        }
    }

    private suspend fun ensureEmptyLedger() {
        if (transferGroupDao.count() > 0 ||
            ledgerEntryDao.count() > 0 ||
            debtDao.count() > 0
        ) {
            throw ImportException(
                "当前账本已有流水或债务，导入会破坏余额一致性，已中止。" +
                    "请在新安装或空账本中导入",
            )
        }
    }
}

private const val DEFAULT_CREDIT_LIMIT_CENTS = 100_000L

private class ImportSession(
    private val now: Long,
    private val accountDao: AccountDao,
    private val subCategoryDao: SubCategoryDao,
    private val projectDao: ProjectDao,
    private val counterpartyDao: CounterpartyDao,
    private val transferGroupDao: TransferGroupDao,
    private val ledgerEntryDao: LedgerEntryDao,
    private val debtDao: DebtDao,
) {

    private val accountsByName = LinkedHashMap<String, AccountEntity>()
    private val resolvedAccounts = HashMap<String, AccountEntity>()
    private val accountStats = LinkedHashMap<String, AccountStat>()

    private val subCategoriesById = HashMap<String, SubCategoryEntity>()
    private val subCategoriesByKey = HashMap<SubCategoryKey, SubCategoryEntity>()
    private val projectsById = HashMap<String, ProjectEntity>()
    private val projectsByKey = HashMap<ProjectKey, ProjectEntity>()

    private val counterpartiesByName = HashMap<String, CounterpartyEntity>()

    suspend fun execute(
        parsed: ParsedImport,
        onProgress: (processedGroups: Int, totalGroups: Int) -> Unit,
    ): ImportSummary {
        loadMasterData()
        collectAccountStats(parsed)
        resolveAccounts()

        onProgress(0, parsed.groups.size)
        parsed.groups.forEachIndexed { index, group ->
            insertGroup(group)
            val processed = index + 1
            // 大文件节流进度回调，避免每个交易组都触发一次 UI 重组。
            if (processed == 1 || processed == parsed.groups.size || processed % 20 == 0) {
                onProgress(processed, parsed.groups.size)
            }
        }

        applyAccountFinalBalances()
        return ImportSummary(
            groupCount = parsed.groups.size,
            entryCount = parsed.entryCount,
        )
    }

    private suspend fun loadMasterData() {
        accountDao.getAll().forEach { entity ->
            accountsByName.putIfAbsent(entity.name, entity)
        }
        subCategoryDao.getAll().forEach { entity ->
            subCategoriesById[entity.id] = entity
            subCategoriesByKey.putIfAbsent(
                SubCategoryKey(entity.type, entity.name),
                entity,
            )
        }
        projectDao.getAll().forEach { entity ->
            projectsById[entity.id] = entity
            projectsByKey.putIfAbsent(
                ProjectKey(entity.subCategoryId, entity.name),
                entity,
            )
        }
        counterpartyDao.getAll().forEach { entity ->
            counterpartiesByName.putIfAbsent(entity.name, entity)
        }
    }

    private fun collectAccountStats(parsed: ParsedImport) {
        parsed.groups.forEach { group ->
            group.entries.forEach { entry ->
                val stat = accountStats.getOrPut(entry.accountName) {
                    AccountStat(type = entry.accountType)
                }
                if (stat.type != entry.accountType) {
                    throw ImportException(
                        "账户“${entry.accountName}”在 CSV 中同时出现多种类型，无法导入",
                    )
                }
                val isLater = group.occurredAtEpoch > stat.finalEpoch ||
                    (group.occurredAtEpoch == stat.finalEpoch &&
                        entry.lineNumber > stat.finalLineNumber)
                if (isLater) {
                    stat.finalEpoch = group.occurredAtEpoch
                    stat.finalLineNumber = entry.lineNumber
                    stat.finalBalanceCents = entry.balanceAfterCents
                }
            }
        }
    }

    private suspend fun resolveAccounts() {
        accountStats.forEach { (name, stat) ->
            val existing = accountsByName[name]
            val account = if (existing != null) {
                if (existing.type != stat.type) {
                    throw ImportException(
                        "账户“$name”已存在，类型为 ${existing.type}，与 CSV 的 ${stat.type} 不一致",
                    )
                }
                existing
            } else {
                val isCredit = stat.type == AccountType.CREDIT
                val created = AccountEntity(
                    id = UUID.randomUUID().toString(),
                    type = stat.type,
                    name = name,
                    balanceCents = 0L,
                    // CSV 不包含额度；信用卡给默认额度，欠款即使超额也原样保留。
                    creditLimitCents = if (isCredit) DEFAULT_CREDIT_LIMIT_CENTS else null,
                    billingDay = if (isCredit) 1 else null,
                    dueDay = if (isCredit) 1 else null,
                    enabled = true,
                    createdAt = now,
                )
                accountDao.insert(created)
                accountsByName[name] = created
                created
            }
            resolvedAccounts[name] = account
        }
    }

    private suspend fun insertGroup(group: ImportGroup) {
        val subCategoryId = resolveSubCategory(group)
        val projectId = resolveProject(group, subCategoryId)

        transferGroupDao.insert(
            TransferGroupEntity(
                id = group.id,
                timestampText = group.timestampText,
                occurredAtEpoch = group.occurredAtEpoch,
                semanticType = group.semanticType,
                category = group.category,
                subCategoryId = subCategoryId,
                projectId = projectId,
                note = group.note,
                linkedGroupId = group.linkedGroupId,
            ),
        )

        ledgerEntryDao.insertAll(
            group.entries.map { entry -> toEntryEntity(group, entry) },
        )

        replayDebt(group)
    }

    private fun toEntryEntity(group: ImportGroup, entry: ImportEntry): LedgerEntryEntity {
        val account = resolvedAccounts[entry.accountName]
            ?: throw ImportException("账户“${entry.accountName}”未能解析")
        return LedgerEntryEntity(
            id = UUID.randomUUID().toString(),
            groupId = group.id,
            accountId = account.id,
            direction = entry.direction,
            amountCents = entry.amountCents,
            balanceAfterCents = entry.balanceAfterCents,
            occurredAtEpoch = group.occurredAtEpoch,
        )
    }

    private suspend fun resolveSubCategory(group: ImportGroup): String? {
        val ref = group.subCategory ?: return null
        val type = if (group.category == Category.INCOME) {
            SubCategoryType.INCOME
        } else {
            SubCategoryType.EXPENSE
        }
        val name = ref.name?.trim()?.takeIf { it.isNotEmpty() }

        if (name != null) {
            subCategoriesByKey[SubCategoryKey(type, name)]?.let { return it.id }
        }
        val csvId = ref.id?.trim()?.takeIf { it.isNotEmpty() }
        if (name == null && csvId != null) {
            subCategoriesById[csvId]?.let { return it.id }
        }

        val id = csvId?.takeIf { !subCategoriesById.containsKey(it) }
            ?: UUID.randomUUID().toString()
        val entity = SubCategoryEntity(
            id = id,
            name = name ?: csvId ?: "未命名分类",
            type = type,
            enabled = true,
        )
        subCategoryDao.insert(entity)
        subCategoriesById[id] = entity
        subCategoriesByKey.putIfAbsent(
            SubCategoryKey(type, entity.name),
            entity,
        )
        return id
    }

    private suspend fun resolveProject(group: ImportGroup, subCategoryId: String?): String? {
        val ref = group.project ?: return null
        if (subCategoryId == null) {
            throw ImportException(
                "交易组 ${group.id} 带有项目但缺少分类，无法导入",
            )
        }
        val name = ref.name?.trim()?.takeIf { it.isNotEmpty() }

        if (name != null) {
            projectsByKey[ProjectKey(subCategoryId, name)]?.let { return it.id }
        }
        val csvId = ref.id?.trim()?.takeIf { it.isNotEmpty() }
        if (name == null && csvId != null) {
            val byId = projectsById[csvId]
            if (byId != null && byId.subCategoryId == subCategoryId) {
                return byId.id
            }
        }

        val id = csvId?.takeIf { !projectsById.containsKey(it) }
            ?: UUID.randomUUID().toString()
        val entity = ProjectEntity(
            id = id,
            name = name ?: csvId ?: "未命名细项",
            subCategoryId = subCategoryId,
            enabled = true,
        )
        projectDao.insert(entity)
        projectsById[id] = entity
        projectsByKey.putIfAbsent(
            ProjectKey(subCategoryId, entity.name),
            entity,
        )
        return id
    }

    private suspend fun resolveCounterparty(rawName: String?): CounterpartyEntity? {
        val name = rawName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        counterpartiesByName[name]?.let { return it }
        val entity = CounterpartyEntity(
            id = UUID.randomUUID().toString(),
            name = name,
            note = "",
        )
        counterpartyDao.insert(entity)
        counterpartiesByName[name] = entity
        return entity
    }

    private suspend fun replayDebt(group: ImportGroup) {
        val amountCents = group.entries.sumOf { it.amountCents }
        when (group.semanticType) {
            SemanticType.DEBT_LEND,
            SemanticType.DEBT_BORROW -> {
                val counterparty = resolveCounterparty(group.counterpartyName)
                    ?: throw ImportException(
                        "交易组 ${group.id} 缺少往来对象，无法恢复债务",
                    )
                val dueDateEpoch = group.dueDateEpoch
                    ?: throw ImportException(
                        "交易组 ${group.id} 缺少约定还款日，无法恢复债务",
                    )
                val direction = if (group.semanticType == SemanticType.DEBT_LEND) {
                    DebtDirection.LEND
                } else {
                    DebtDirection.BORROW
                }
                debtDao.insert(
                    DebtEntity(
                        id = UUID.randomUUID().toString(),
                        counterpartyId = counterparty.id,
                        direction = direction,
                        principalCents = amountCents,
                        settledCents = 0L,
                        dueDateEpoch = dueDateEpoch,
                        issueGroupId = group.id,
                        status = DebtStatus.OPEN,
                        note = group.note,
                    ),
                )
            }

            SemanticType.DEBT_RECEIVE,
            SemanticType.DEBT_REPAY -> {
                val expectedDirection =
                    if (group.semanticType == SemanticType.DEBT_RECEIVE) {
                        DebtDirection.LEND
                    } else {
                        DebtDirection.BORROW
                    }
                val linkedDebt = group.linkedGroupId?.let { linkedGroupId ->
                    debtDao.getByIssueGroupId(linkedGroupId)
                }
                val debt = linkedDebt ?: run {
                    val counterparty = resolveCounterparty(group.counterpartyName)
                        ?: throw ImportException(
                            "交易组 ${group.id} 缺少 linked_group_id 和往来对象，" +
                                "无法找到对应债务",
                        )
                    val candidates = debtDao.getOpenDebtsByCounterpartyName(
                        counterparty.name,
                        expectedDirection,
                    )
                    when {
                        candidates.isEmpty() -> throw ImportException(
                            "交易组 ${group.id} 找不到往来对象“${counterparty.name}”" +
                                "对应的未结清债务",
                        )

                        candidates.size > 1 -> throw ImportException(
                            "交易组 ${group.id} 对应往来对象“${counterparty.name}”有多笔" +
                                "未结清债务，无法安全匹配；请使用包含 linked_group_id 的完整导出",
                        )

                        else -> candidates.single()
                    }
                }
                if (debt.direction != expectedDirection) {
                    throw ImportException(
                        "交易组 ${group.id} 关联的债务方向与交易类型不匹配",
                    )
                }
                val settledCents = debt.settledCents + amountCents
                val updated = debtDao.update(
                    debt.copy(
                        settledCents = settledCents,
                        status = if (settledCents >= debt.principalCents) {
                            DebtStatus.SETTLED
                        } else {
                            DebtStatus.OPEN
                        },
                    ),
                )
                if (updated != 1) {
                    throw ImportException("交易组 ${group.id} 的债务冲减失败")
                }
            }

            else -> Unit
        }
    }

    private suspend fun applyAccountFinalBalances() {
        accountStats.forEach { (name, stat) ->
            val account = resolvedAccounts[name]
                ?: throw ImportException("账户“$name”未能解析")
            val isCredit = account.type == AccountType.CREDIT
            val updated = account.copy(
                balanceCents = stat.finalBalanceCents,
                creditLimitCents = if (isCredit) {
                    account.creditLimitCents ?: DEFAULT_CREDIT_LIMIT_CENTS
                } else {
                    account.creditLimitCents
                },
                billingDay = if (isCredit) account.billingDay ?: 1 else account.billingDay,
                dueDay = if (isCredit) account.dueDay ?: 1 else account.dueDay,
            )
            if (accountDao.update(updated) != 1) {
                throw ImportException("账户“$name”余额恢复失败")
            }
        }
    }

    private class AccountStat(val type: AccountType) {
        var finalBalanceCents: Long = 0L
        var finalEpoch: Long = Long.MIN_VALUE
        var finalLineNumber: Int = -1
    }

    private data class SubCategoryKey(
        val type: SubCategoryType,
        val name: String,
    )

    private data class ProjectKey(
        val subCategoryId: String,
        val name: String,
    )
}
