package lab.amateur.note.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import lab.amateur.note.data.export.BackupSnapshot
import lab.amateur.note.data.export.CsvExportWriter
import lab.amateur.note.data.local.NiceNoteDatabase
import lab.amateur.note.data.local.dao.AccountDao
import lab.amateur.note.data.local.dao.CounterpartyDao
import lab.amateur.note.data.local.dao.DebtDao
import lab.amateur.note.data.local.dao.LedgerEntryDao
import lab.amateur.note.data.local.dao.ProjectDao
import lab.amateur.note.data.local.dao.SubCategoryDao
import lab.amateur.note.domain.repository.ExportRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

class ExportRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: NiceNoteDatabase,
    private val accountDao: AccountDao,
    private val subCategoryDao: SubCategoryDao,
    private val projectDao: ProjectDao,
    private val counterpartyDao: CounterpartyDao,
    private val debtDao: DebtDao,
    private val ledgerEntryDao: LedgerEntryDao,
) : ExportRepository {

    override suspend fun exportCsv(
        uri: Uri,
        startEpochMillis: Long?,
        endEpochMillis: Long?,
    ): Int = withContext(Dispatchers.IO) {
        // 在同一个读事务中取账户/主数据/债务快照与分录，保证备份内部一致。
        val snapshot = database.withTransaction {
            BackupSnapshot(
                accounts = accountDao.getAll(),
                subCategories = subCategoryDao.getAll(),
                projects = projectDao.getAll(),
                counterparties = counterpartyDao.getAll(),
                debts = debtDao.getAll(),
                entries = ledgerEntryDao.getExportRows(startEpochMillis, endEpochMillis),
                exportedAtEpoch = System.currentTimeMillis(),
                isPartial = startEpochMillis != null || endEpochMillis != null,
            )
        }
        val csvBytes = CsvExportWriter.build(snapshot).toByteArray(Charsets.UTF_8)

        // 先查询并组装完整 CSV，再打开目标文件写入：
        // 查询/组装失败时不会截断用户原有文件（technical-design.md §7）。
        val output = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("无法打开所选文件")
        output.use { stream ->
            stream.write(csvBytes)
            stream.flush()
        }
        snapshot.entries.size
    }
}
