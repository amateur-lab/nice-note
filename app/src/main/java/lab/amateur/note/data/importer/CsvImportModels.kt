package lab.amateur.note.data.importer

import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.model.DebtStatus
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.SubCategoryType

internal data class BackupAccount(
    val id: String,
    val name: String,
    val type: AccountType,
    val balanceCents: Long,
    val creditLimitCents: Long?,
    val billingDay: Int?,
    val dueDay: Int?,
    val enabled: Boolean,
    val createdAtEpoch: Long,
)

internal data class BackupSubCategory(
    val id: String,
    val name: String,
    val type: SubCategoryType,
    val enabled: Boolean,
)

internal data class BackupProject(
    val id: String,
    val name: String,
    val subCategoryId: String,
    val enabled: Boolean,
)

internal data class BackupCounterparty(
    val id: String,
    val name: String,
    val note: String,
)

internal data class BackupGroup(
    val id: String,
    val timestampText: String,
    val occurredAtEpoch: Long,
    val semanticType: SemanticType,
    val category: Category,
    val subCategoryId: String?,
    val projectId: String?,
    val note: String,
    val linkedGroupId: String?,
)

internal data class BackupEntry(
    val groupId: String,
    val accountId: String,
    val direction: EntryDirection,
    val amountCents: Long,
    val balanceAfterCents: Long,
)

internal data class BackupDebt(
    val id: String,
    val counterpartyId: String,
    val direction: DebtDirection,
    val principalCents: Long,
    val settledCents: Long,
    val dueDateEpoch: Long?,
    val issueGroupId: String,
    val status: DebtStatus,
    val note: String,
)

/**
 * v2 备份解析结果：主数据与债务为全量快照，交易组/分录按导出范围过滤。
 * [isPartial] 为 true 时由调用方拒绝导入。
 */
internal data class ParsedBackup(
    val isPartial: Boolean,
    val exportedAtEpoch: Long,
    val accounts: List<BackupAccount>,
    val subCategories: List<BackupSubCategory>,
    val projects: List<BackupProject>,
    val counterparties: List<BackupCounterparty>,
    val groups: List<BackupGroup>,
    val entries: List<BackupEntry>,
    val debts: List<BackupDebt>,
)
