package lab.amateur.note.presentation.export

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class ExportRangeOption(val label: String) {
    ALL("全部"),
    THIS_MONTH("本月"),
    CUSTOM("自定义"),
}

/**
 * 导出时间范围。startEpochMillis 含、endEpochMillis 不含；null 表示该端不设限。
 */
data class ExportTimeRange(
    val startEpochMillis: Long?,
    val endEpochMillis: Long?,
)

private val exportFileNameFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

fun defaultExportFileName(now: LocalDateTime = LocalDateTime.now()): String =
    "NiceNote_${now.format(exportFileNameFormatter)}.csv"

/**
 * 规范化用户输入的文件名：去除首尾空白，缺省 .csv 后缀时补齐。
 * 返回空串表示用户未输入有效文件名。
 */
fun normalizeExportFileName(input: String): String {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.endsWith(".csv", ignoreCase = true)) trimmed else "$trimmed.csv"
}

/**
 * 将界面选择解析为查询用时间范围。
 * 自定义范围缺少日期或起止颠倒时返回 null（界面据此禁用导出）。
 */
fun resolveExportTimeRange(
    option: ExportRangeOption,
    customStartDate: LocalDate?,
    customEndDate: LocalDate?,
    nowEpochMillis: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): ExportTimeRange? = when (option) {
    ExportRangeOption.ALL -> ExportTimeRange(
        startEpochMillis = null,
        endEpochMillis = null,
    )

    ExportRangeOption.THIS_MONTH -> {
        val monthStart = Instant.ofEpochMilli(nowEpochMillis)
            .atZone(zone)
            .toLocalDate()
            .withDayOfMonth(1)
        ExportTimeRange(
            startEpochMillis = monthStart.atStartOfDay(zone).toInstant().toEpochMilli(),
            endEpochMillis = monthStart
                .plusMonths(1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli(),
        )
    }

    ExportRangeOption.CUSTOM -> {
        if (customStartDate == null || customEndDate == null || customStartDate > customEndDate) {
            null
        } else {
            ExportTimeRange(
                startEpochMillis = customStartDate
                    .atStartOfDay(zone)
                    .toInstant()
                    .toEpochMilli(),
                // 结束日期按自然日包含：查询上界取次日 00:00（不含）
                endEpochMillis = customEndDate
                    .plusDays(1)
                    .atStartOfDay(zone)
                    .toInstant()
                    .toEpochMilli(),
            )
        }
    }
}

/**
 * 自定义范围校验提示；null 表示范围有效。
 */
fun customRangeErrorMessage(
    customStartDate: LocalDate?,
    customEndDate: LocalDate?,
): String? = when {
    customStartDate == null || customEndDate == null -> "请选择起止日期"
    customStartDate > customEndDate -> "开始日期不能晚于结束日期"
    else -> null
}
