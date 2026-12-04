package com.nicenote.domain.usecase

import com.nicenote.domain.model.DashboardData
import com.nicenote.domain.model.DashboardRangeOption
import com.nicenote.domain.model.DashboardTimeRange
import com.nicenote.domain.repository.DashboardRepository
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

class GetDashboardUseCase @Inject constructor(
    private val dashboardRepository: DashboardRepository,
) {

    /**
     * 监听账户透视数据。[timeRange] 仅作用于收支、分类与投资期间买卖统计；
     * 账户余额与债务汇总为当前快照，不随区间变化。
     *
     * 区间按设备时区计算：本月/本年为当前自然月/自然年；至今为全部历史至当前时刻；
     * 自定义区间按自然日包含首尾。
     */
    operator fun invoke(
        timeRange: DashboardTimeRange = DashboardTimeRange(),
        nowEpochMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Flow<DashboardData> {
        val (startEpoch, endEpoch) = resolveDashboardRange(timeRange, nowEpochMillis, zone)
        return dashboardRepository.observeDashboard(
            startEpoch = startEpoch,
            endEpoch = endEpoch,
        )
    }
}

/**
 * 将界面选择解析为查询区间：startEpoch 含、endEpoch 不含。
 * 自定义区间缺少日期或起止颠倒时回退到本月，保证查询始终有有效区间。
 */
fun resolveDashboardRange(
    timeRange: DashboardTimeRange,
    nowEpochMillis: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): Pair<Long, Long> {
    val today = Instant.ofEpochMilli(nowEpochMillis).atZone(zone).toLocalDate()
    val monthRange = {
        val start = today.withDayOfMonth(1).atStartOfDay(zone)
        start.toInstant().toEpochMilli() to start.plusMonths(1).toInstant().toEpochMilli()
    }

    return when (timeRange.option) {
        DashboardRangeOption.THIS_MONTH -> monthRange()

        DashboardRangeOption.THIS_YEAR -> {
            val start = today.withDayOfYear(1).atStartOfDay(zone)
            start.toInstant().toEpochMilli() to start.plusYears(1).toInstant().toEpochMilli()
        }

        DashboardRangeOption.UP_TO_NOW ->
            Long.MIN_VALUE to nowEpochMillis

        DashboardRangeOption.CUSTOM -> {
            val startDate = timeRange.customStartDate
            val endDate = timeRange.customEndDate
            if (startDate == null || endDate == null || startDate > endDate) {
                monthRange()
            } else {
                startDate.atStartOfDay(zone).toInstant().toEpochMilli() to
                    // 结束日按自然日包含：查询上界取次日 00:00（不含）
                    endDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            }
        }
    }
}
