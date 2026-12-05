package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.DashboardData
import lab.amateur.note.domain.model.DashboardRangeOption
import lab.amateur.note.domain.model.DashboardTimeRange
import lab.amateur.note.domain.repository.DashboardRepository
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

class GetDashboardUseCase @Inject constructor(
    private val dashboardRepository: DashboardRepository,
) {

    /**
     * 监听账户透视数据。[timeRange] 仅作用于收支与分类统计；
     * [investmentTimeRange] 独立作用于投资期间转入/转出与买入/卖出统计。
     * 账户余额、投资资产与债务汇总为当前快照，不随区间变化。
     *
     * 区间按设备时区计算：本月/本年为当前自然月/自然年；至今为全部历史至当前时刻；
     * 自定义区间按自然日包含首尾。
     */
    operator fun invoke(
        timeRange: DashboardTimeRange = DashboardTimeRange(),
        investmentTimeRange: DashboardTimeRange = DashboardTimeRange(),
        nowEpochMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Flow<DashboardData> {
        val (startEpoch, endEpoch) = resolveDashboardRange(timeRange, nowEpochMillis, zone)
        val (investmentStartEpoch, investmentEndEpoch) =
            resolveDashboardRange(investmentTimeRange, nowEpochMillis, zone)
        return dashboardRepository.observeDashboard(
            startEpoch = startEpoch,
            endEpoch = endEpoch,
            investmentStartEpoch = investmentStartEpoch,
            investmentEndEpoch = investmentEndEpoch,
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
