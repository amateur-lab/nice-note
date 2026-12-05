package lab.amateur.note.domain.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 时间处理的唯一入口：BR-11 规定的 yyyy-MM-dd-HH-mm-ss-ff 文本、日期与 epoch 互转、
 * 以及界面展示用的格式化都在这里完成，避免各层各自拼接导致格式不一致。
 */
object TimeUtils {

    private val timestampFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm-ss-SS", Locale.US)

    private val displayDateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy年MM月dd日 HH:mm", Locale.CHINA)

    private val displayDateFormatter =
        DateTimeFormatter.ofPattern("yyyy年MM月dd日", Locale.CHINA)

    /**
     * 生成交易组的 timestampText（BR-11）：`yyyy-MM-dd-HH-mm-ss-ff`，
     * 其中 ff 为毫秒的百分位（向下截断）。
     */
    fun formatTimestampText(
        epochMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = Instant.ofEpochMilli(epochMillis)
        .atZone(zone)
        .format(timestampFormatter)

    /**
     * 解析 BR-11 的时间文本为 epoch 毫秒，用于 CSV 导入。
     * 文本按导出时的设备时区解释；跨时区恢复时以目标设备时区为准。
     */
    fun parseTimestampText(
        text: String,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long = LocalDateTime.parse(text, timestampFormatter)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    /** 将 epoch 毫秒转换为指定时区下的自然日，用于列表按日期分组。 */
    fun toLocalDate(
        epochMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): LocalDate = Instant.ofEpochMilli(epochMillis)
        .atZone(zone)
        .toLocalDate()

    /**
     * 将“自然日 + 时:分”组合为 epoch 毫秒。
     * 秒与毫秒默认取 0；界面改时间时传入原值的秒/毫秒，避免同一分钟内
     * 跨进程生成完全相同的交易组 id。夏令时跳变时由 ZonedDateTime 按标准规则调整。
     */
    fun toEpochMillis(
        date: LocalDate,
        hour: Int,
        minute: Int,
        second: Int = 0,
        millisecond: Int = 0,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long = date.atTime(hour, minute, second, millisecond * 1_000_000)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    /** 交易时间展示文本，精确到分钟：`yyyy年MM月dd日 HH:mm`。 */
    fun formatDateTimeForDisplay(
        epochMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = Instant.ofEpochMilli(epochMillis)
        .atZone(zone)
        .format(displayDateTimeFormatter)

    /** 仅日期展示文本：`yyyy年MM月dd日`（约定还款日等）。 */
    fun formatDateForDisplay(
        epochMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = Instant.ofEpochMilli(epochMillis)
        .atZone(zone)
        .format(displayDateFormatter)

    /** 自然日零点对应的 epoch 毫秒，用于保存“约定还款日”这类纯日期字段。 */
    fun dateToEpochMillis(
        date: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

    /**
     * 流水日期分组标题：今天、昨天、当年内显示 `12月04日`，跨年补全年份。
     */
    fun dateGroupLabel(date: LocalDate, today: LocalDate = LocalDate.now()): String = when {
        date == today -> "今天"
        date == today.minusDays(1) -> "昨天"
        date.year == today.year -> "%02d月%02d日".format(
            Locale.US,
            date.monthValue,
            date.dayOfMonth,
        )
        else -> "%d年%02d月%02d日".format(
            Locale.US,
            date.year,
            date.monthValue,
            date.dayOfMonth,
        )
    }
}
