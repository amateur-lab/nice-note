package lab.amateur.note.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import lab.amateur.note.data.importer.CsvImportParser
import lab.amateur.note.data.importer.ParsedBackup
import lab.amateur.note.data.local.NiceNoteDatabase
import lab.amateur.note.data.local.dao.AccountDao
import lab.amateur.note.data.local.dao.CounterpartyDao
import lab.amateur.note.data.local.dao.DebtDao
import lab.amateur.note.data.local.dao.LedgerEntryDao
import lab.amateur.note.data.local.dao.ProjectDao
import lab.amateur.note.data.local.dao.SubCategoryDao
import lab.amateur.note.data.local.dao.TransferGroupDao
import lab.amateur.note.data.local.entity.AccountEntity
import lab.amateur.note.data.local.entity.CounterpartyEntity
import lab.amateur.note.data.local.entity.DebtEntity
import lab.amateur.note.data.local.entity.LedgerEntryEntity
import lab.amateur.note.data.local.entity.ProjectEntity
import lab.amateur.note.data.local.entity.SubCategoryEntity
import lab.amateur.note.data.local.entity.TransferGroupEntity
import lab.amateur.note.domain.exception.ImportException
import lab.amateur.note.domain.model.ImportSummary
import lab.amateur.note.domain.repository.ImportRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

/**
 * v2 备份恢复：整份文件在同一个 Room 事务内恢复，任何失败全部回滚。
 *
 * - 只接受 v2 完整备份；部分导出（时间范围）直接拒绝；
 * - 要求当前没有交易组、分录或债务，随后清空并替换账户/分类/项目/往来对象；
 * - 账户余额、信用卡额度、账期、债务结算状态均按快照原样恢复，不做重算。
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

        importParsed(CsvImportParser.parse(text), onProgress)
    }

    private suspend fun importParsed(
        parsed: ParsedBackup,
        onProgress: (processedGroups: Int, totalGroups: Int) -> Unit,
    ): ImportSummary {
        if (parsed.isPartial) {
            throw ImportException(
                "该文件是时间范围导出的部分备份，不包含完整流水，不能用于恢复；" +
                    "请选择“全部”范围重新导出",
            )
        }

        return database.withTransaction {
            ensureRestorableLedger()
            // 备份是完整快照：清空当前主数据与账户，按文件内容精确替换。
            projectDao.deleteAll()
            subCategoryDao.deleteAll()
            accountDao.deleteAll()
            counterpartyDao.deleteAll()
            insertBackup(parsed, onProgress)
        }
    }

    private suspend fun ensureRestorableLedger() {
        if (transferGroupDao.count() > 0 ||
            ledgerEntryDao.count() > 0 ||
            debtDao.count() > 0
        ) {
            throw ImportException(
                "当前账本已有流水或债务，导入会覆盖现有数据，已中止。" +
                    "请在新安装或空账本中导入",
            )
        }
    }

    private suspend fun insertBackup(
        parsed: ParsedBackup,
        onProgress: (processedGroups: Int, totalGroups: Int) -> Unit,
    ): ImportSummary {
        val totalGroups = parsed.groups.size
        onProgress(0, totalGroups)

        accountDao.insertAll(
            parsed.accounts.map { account ->
                AccountEntity(
                    id = account.id,
                    type = account.type,
                    name = account.name,
                    balanceCents = account.balanceCents,
                    creditLimitCents = account.creditLimitCents,
                    billingDay = account.billingDay,
                    dueDay = account.dueDay,
                    enabled = account.enabled,
                    createdAt = account.createdAtEpoch,
                )
            },
        )

        subCategoryDao.insertAll(
            parsed.subCategories.map { subCategory ->
                SubCategoryEntity(
                    id = subCategory.id,
                    name = subCategory.name,
                    type = subCategory.type,
                    enabled = subCategory.enabled,
                )
            },
        )

        projectDao.insertAll(
            parsed.projects.map { project ->
                ProjectEntity(
                    id = project.id,
                    name = project.name,
                    subCategoryId = project.subCategoryId,
                    enabled = project.enabled,
                )
            },
        )

        counterpartyDao.insertAll(
            parsed.counterparties.map { counterparty ->
                CounterpartyEntity(
                    id = counterparty.id,
                    name = counterparty.name,
                    note = counterparty.note,
                )
            },
        )

        transferGroupDao.insertAll(
            parsed.groups.map { group ->
                TransferGroupEntity(
                    id = group.id,
                    timestampText = group.timestampText,
                    occurredAtEpoch = group.occurredAtEpoch,
                    semanticType = group.semanticType,
                    category = group.category,
                    subCategoryId = group.subCategoryId,
                    projectId = group.projectId,
                    note = group.note,
                    linkedGroupId = group.linkedGroupId,
                )
            },
        )

        val occurredAtByGroup = parsed.groups.associate { it.id to it.occurredAtEpoch }
        ledgerEntryDao.insertAll(
            parsed.entries.map { entry ->
                LedgerEntryEntity(
                    id = UUID.randomUUID().toString(),
                    groupId = entry.groupId,
                    accountId = entry.accountId,
                    direction = entry.direction,
                    amountCents = entry.amountCents,
                    balanceAfterCents = entry.balanceAfterCents,
                    occurredAtEpoch = occurredAtByGroup.getValue(entry.groupId),
                )
            },
        )

        debtDao.insertAll(
            parsed.debts.map { debt ->
                DebtEntity(
                    id = debt.id,
                    counterpartyId = debt.counterpartyId,
                    direction = debt.direction,
                    principalCents = debt.principalCents,
                    settledCents = debt.settledCents,
                    dueDateEpoch = debt.dueDateEpoch,
                    issueGroupId = debt.issueGroupId,
                    status = debt.status,
                    note = debt.note,
                )
            },
        )

        onProgress(totalGroups, totalGroups)
        return ImportSummary(
            groupCount = parsed.groups.size,
            entryCount = parsed.entries.size,
        )
    }
}
