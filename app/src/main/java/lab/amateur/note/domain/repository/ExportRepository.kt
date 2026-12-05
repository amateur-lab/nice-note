package lab.amateur.note.domain.repository

import android.net.Uri

interface ExportRepository {

    /**
     * 组装 v2 备份 CSV 并写入 SAF 返回的 [uri]。
     *
     * 账户、分类、项目、往来对象与债务为当前全量快照；分录按交易组时间过滤。
     * 指定时间范围时文件标记为部分备份（不可用于恢复）。
     *
     * @param startEpochMillis 起始时间（含）；null 表示不限制
     * @param endEpochMillis 结束时间（不含）；null 表示不限制
     * @return 写入的分录行数
     */
    suspend fun exportCsv(
        uri: Uri,
        startEpochMillis: Long?,
        endEpochMillis: Long?,
    ): Int
}
