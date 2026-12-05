package lab.amateur.note.data.local.model

import androidx.room.ColumnInfo
import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.SemanticType

/**
 * v2 备份导出查询投影：分录行加上所属交易组信息。
 * 账户、分类、项目、往来对象与债务由各自的快照查询提供，不再在分录行中联表重复。
 */
data class ExportRow(
    @ColumnInfo(name = "group_id") val groupId: String,
    @ColumnInfo(name = "timestamp_text") val timestampText: String,
    @ColumnInfo(name = "occurred_at_epoch") val occurredAtEpoch: Long,
    @ColumnInfo(name = "semantic_type") val semanticType: SemanticType,
    val category: Category,
    @ColumnInfo(name = "sub_category_id") val subCategoryId: String?,
    @ColumnInfo(name = "project_id") val projectId: String?,
    val note: String,
    @ColumnInfo(name = "linked_group_id") val linkedGroupId: String?,
    @ColumnInfo(name = "account_id") val accountId: String,
    val direction: EntryDirection,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    @ColumnInfo(name = "balance_after_cents") val balanceAfterCents: Long,
)
