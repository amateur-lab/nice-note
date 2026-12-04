package com.nicenote.domain.model

import java.time.LocalDate

/**
 * 账户透视统计区的时间筛选选项。
 * 仅作用于收支汇总、收入/支出分类与投资资金面/交易面统计；
 * 顶部总资产/总负债/应收/应付是当前快照，不随筛选变化。
 */
enum class DashboardRangeOption {
    THIS_MONTH,
    THIS_YEAR,
    UP_TO_NOW,
    CUSTOM,
}

/**
 * 账户透视统计区当前选中的时间范围。
 * [customStartDate] 与 [customEndDate] 仅在 [DashboardRangeOption.CUSTOM] 下生效，
 * 均为自然日且包含首尾两天；切换到其他选项时保留，便于再次打开自定义选择器。
 */
data class DashboardTimeRange(
    val option: DashboardRangeOption = DashboardRangeOption.THIS_MONTH,
    val customStartDate: LocalDate? = null,
    val customEndDate: LocalDate? = null,
)
