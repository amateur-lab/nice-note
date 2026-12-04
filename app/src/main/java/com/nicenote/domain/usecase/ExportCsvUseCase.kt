package com.nicenote.domain.usecase

import android.net.Uri
import com.nicenote.domain.repository.ExportRepository
import javax.inject.Inject

class ExportCsvUseCase @Inject constructor(
    private val exportRepository: ExportRepository,
) {

    /**
     * 将指定时间范围内的分录导出为 CSV，写入 SAF 返回的目标 [uri]。
     * @return 导出的数据行数（不含表头）
     */
    suspend operator fun invoke(
        uri: Uri,
        startEpochMillis: Long?,
        endEpochMillis: Long?,
    ): Int = exportRepository.exportCsv(uri, startEpochMillis, endEpochMillis)
}
