package com.nicenote.domain.repository

import android.net.Uri
import com.nicenote.domain.model.ImportSummary

interface ImportRepository {

    /**
     * 从 SAF 返回的 [uri] 读取 NiceNote 导出的 CSV，聚合后整体导入。
     *
     * 安全约束：
     * - 仅支持空账本（没有交易组、分录或债务），否则整体中止；
     * - 所有写入在同一个 Room 事务内完成，失败全部回滚；
     * - 直接恢复分录 balance_after 与账户最终余额，不做业务余额校验。
     *
     * @param onProgress 每个交易组写入后回调 (已处理组数, 总组数)
     */
    suspend fun importCsv(
        uri: Uri,
        onProgress: (processedGroups: Int, totalGroups: Int) -> Unit = { _, _ -> },
    ): ImportSummary
}
