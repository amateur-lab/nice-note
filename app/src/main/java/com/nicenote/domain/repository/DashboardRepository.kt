package com.nicenote.domain.repository

import com.nicenote.domain.model.DashboardData
import kotlinx.coroutines.flow.Flow

interface DashboardRepository {

    /**
     * 监听账户透视数据。月份区间为 monthStartEpoch（含）至 monthEndEpoch（不含）。
     * 账户余额、交易组或分录任意变化都会触发重新查询。
     */
    fun observeDashboard(monthStartEpoch: Long, monthEndEpoch: Long): Flow<DashboardData>
}
