package lab.amateur.note.domain.repository

import lab.amateur.note.domain.model.DashboardData
import kotlinx.coroutines.flow.Flow

interface DashboardRepository {

    /**
     * 监听账户透视数据。收支区间为 startEpoch（含）至 endEpoch（不含），
     * 仅作用于收支与分类；投资区间为 investmentStartEpoch（含）至
     * investmentEndEpoch（不含），仅作用于投资期间转入/转出与买入/卖出。
     * 两个区间相互独立；账户余额、投资资产与债务汇总始终为当前快照。
     * 账户余额、交易组或分录任意变化都会触发重新查询。
     */
    fun observeDashboard(
        startEpoch: Long,
        endEpoch: Long,
        investmentStartEpoch: Long,
        investmentEndEpoch: Long,
    ): Flow<DashboardData>
}
