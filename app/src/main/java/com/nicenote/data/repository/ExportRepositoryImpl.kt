package com.nicenote.data.repository

import android.content.Context
import android.net.Uri
import com.nicenote.data.export.CsvExportWriter
import com.nicenote.data.local.dao.LedgerEntryDao
import com.nicenote.data.local.dao.SubCategoryDao
import com.nicenote.domain.repository.ExportRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

class ExportRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ledgerEntryDao: LedgerEntryDao,
    private val subCategoryDao: SubCategoryDao,
) : ExportRepository {

    override suspend fun exportCsv(
        uri: Uri,
        startEpochMillis: Long?,
        endEpochMillis: Long?,
    ): Int = withContext(Dispatchers.IO) {
        // 先查询并组装完整 CSV，再打开目标文件写入：
        // 查询/组装失败时不会截断用户原有文件（technical-design.md §7）。
        val rows = ledgerEntryDao.getExportRows(startEpochMillis, endEpochMillis)
        val subCategoryNames = subCategoryDao.getAll().associate { it.id to it.name }
        val csvBytes = CsvExportWriter.build(rows, subCategoryNames).toByteArray(Charsets.UTF_8)

        val output = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("无法打开所选文件")
        output.use { stream ->
            stream.write(csvBytes)
            stream.flush()
        }
        rows.size
    }
}
