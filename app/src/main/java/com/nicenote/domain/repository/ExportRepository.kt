package com.nicenote.domain.repository

import android.net.Uri

interface ExportRepository {

    /**
     * 查询指定时间范围内的分录（按交易组时间过滤），按 technical-design.md §7 组装 CSV
     * 并写入 SAF 返回的 [uri]。
     *
     * @param startEpochMillis 起始时间（含）；null 表示不限制
     * @param endEpochMillis 结束时间（不含）；null 表示不限制
     * @return 写入的数据行数（不含表头）
     */
    suspend fun exportCsv(
        uri: Uri,
        startEpochMillis: Long?,
        endEpochMillis: Long?,
    ): Int
}
