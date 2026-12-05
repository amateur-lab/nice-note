package lab.amateur.note.presentation.account

import lab.amateur.note.domain.model.RecentRecord
import lab.amateur.note.domain.util.TimeUtils
import java.time.LocalDate
import java.time.ZoneId

/**
 * 最近记录按自然日分组后的展示模型，label 为“今天 / 昨天 / 12月04日”等标题。
 */
data class RecentRecordGroup(
    val date: LocalDate,
    val label: String,
    val records: List<RecentRecord>,
)

/**
 * 按 occurredAtEpoch 在 [zone] 下的自然日分组，日期倒序、组内时间倒序。
 * [today] 显式传入便于单元测试跨年与“今天/昨天”的边界。
 */
fun groupRecentRecordsByDate(
    records: List<RecentRecord>,
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(zone),
): List<RecentRecordGroup> = records
    .groupBy { TimeUtils.toLocalDate(it.occurredAtEpoch, zone) }
    .entries
    // 用 epochDay 排序，避免依赖 LocalDate 的 Java Comparable 泛型签名
    .sortedByDescending { it.key.toEpochDay() }
    .map { (date, items) ->
        RecentRecordGroup(
            date = date,
            label = TimeUtils.dateGroupLabel(date, today),
            records = items.sortedByDescending { it.occurredAtEpoch },
        )
    }
