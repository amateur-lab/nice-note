package com.nicenote.domain.usecase

import com.nicenote.domain.model.DashboardData
import com.nicenote.domain.repository.DashboardRepository
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

class GetDashboardUseCase @Inject constructor(
    private val dashboardRepository: DashboardRepository,
) {

    /**
     * 以设备时区计算“当前自然月”区间：月初 00:00（含）至下月月初 00:00（不含）。
     * FR-06 要求按月统计；区间在 ViewModel 创建时确定。
     */
    operator fun invoke(nowEpochMillis: Long = System.currentTimeMillis()): Flow<DashboardData> {
        val zone = ZoneId.systemDefault()
        val monthStart = Instant.ofEpochMilli(nowEpochMillis)
            .atZone(zone)
            .toLocalDate()
            .withDayOfMonth(1)
            .atStartOfDay(zone)
        val monthEnd = monthStart.plusMonths(1)

        return dashboardRepository.observeDashboard(
            monthStartEpoch = monthStart.toInstant().toEpochMilli(),
            monthEndEpoch = monthEnd.toInstant().toEpochMilli(),
        )
    }
}
