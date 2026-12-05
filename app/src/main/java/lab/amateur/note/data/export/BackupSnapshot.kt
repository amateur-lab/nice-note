package lab.amateur.note.data.export

import lab.amateur.note.data.local.entity.AccountEntity
import lab.amateur.note.data.local.entity.CounterpartyEntity
import lab.amateur.note.data.local.entity.DebtEntity
import lab.amateur.note.data.local.entity.ProjectEntity
import lab.amateur.note.data.local.entity.SubCategoryEntity
import lab.amateur.note.data.local.model.ExportRow

/**
 * v2 备份快照：账户、主数据与债务为当前全量快照，分录按导出范围过滤。
 *
 * [isPartial] 为 true 表示选择了“本月/自定义”等时间范围；此时账户余额和主数据
 * 是导出时的当前状态，而分录只是子集，不能用于恢复。导入端会拒绝部分备份。
 */
data class BackupSnapshot(
    val accounts: List<AccountEntity>,
    val subCategories: List<SubCategoryEntity>,
    val projects: List<ProjectEntity>,
    val counterparties: List<CounterpartyEntity>,
    val debts: List<DebtEntity>,
    val entries: List<ExportRow>,
    val exportedAtEpoch: Long,
    val isPartial: Boolean,
)
