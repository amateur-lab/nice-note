package lab.amateur.note.domain.usecase

import android.net.Uri
import lab.amateur.note.domain.repository.ExportRepository
import javax.inject.Inject

class ExportCsvUseCase @Inject constructor(
    private val exportRepository: ExportRepository,
) {

    /**
     * 将 v2 备份写入 SAF 返回的目标 [uri]；账户/主数据/债务为全量快照，
     * 分录按指定时间范围过滤（非全部范围时文件标记为部分备份）。
     * @return 导出的分录行数
     */
    suspend operator fun invoke(
        uri: Uri,
        startEpochMillis: Long?,
        endEpochMillis: Long?,
    ): Int = exportRepository.exportCsv(uri, startEpochMillis, endEpochMillis)
}
