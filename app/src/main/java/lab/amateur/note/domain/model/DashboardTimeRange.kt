package lab.amateur.note.domain.model

import java.time.LocalDate

/**
 * 账户透视统计区的时间筛选选项。
 * 收支与投资各自持有一份实例：收支区间作用于收支汇总与收入/支出分类，
 * 投资区间作用于投资资金面/交易面统计，两者互不影响；
 * 顶部总资产/总负债/应收/应付与总投资资产是当前快照，不随筛选变化。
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
 * 收支与投资各自维护一份，互不覆盖。
 */
data class DashboardTimeRange(
    val option: DashboardRangeOption = DashboardRangeOption.THIS_MONTH,
    val customStartDate: LocalDate? = null,
    val customEndDate: LocalDate? = null,
)
