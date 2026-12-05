package lab.amateur.note.data.local.model

import androidx.room.ColumnInfo
import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.SemanticType

/**
 * 主界面最近记录的查询投影：每个交易组一行，amount 取组内分录金额，
 * accountNames 为组内涉及账户名称（逗号分隔）。
 * entryDirection 仅用于还原投资交易的买卖方向（单条分录）。
 */
data class RecentRecordRow(
    val id: String,
    @ColumnInfo(name = "semantic_type") val semanticType: SemanticType,
    val category: Category,
    @ColumnInfo(name = "sub_category_id") val subCategoryId: String?,
    val note: String,
    @ColumnInfo(name = "occurred_at_epoch") val occurredAtEpoch: Long,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    @ColumnInfo(name = "account_names") val accountNames: String,
    @ColumnInfo(name = "entry_direction") val entryDirection: EntryDirection?,
)
