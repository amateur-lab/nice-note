package com.nicenote.domain.repository

import com.nicenote.domain.model.DashboardData
import kotlinx.coroutines.flow.Flow

interface DashboardRepository {

    /**
     * 监听账户透视数据。统计区间为 startEpoch（含）至 endEpoch（不含），
     * 仅作用于收支、分类与投资期间买卖；账户余额与债务汇总始终为当前快照。
     * 账户余额、交易组或分录任意变化都会触发重新查询。
     */
    fun observeDashboard(startEpoch: Long, endEpoch: Long): Flow<DashboardData>
}
