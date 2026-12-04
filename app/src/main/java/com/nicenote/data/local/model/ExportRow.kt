package com.nicenote.data.local.model

import androidx.room.ColumnInfo
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.SemanticType

/**
 * CSV 导出查询投影（technical-design.md §7）：每行一条分录，联表带出所属交易组与账户信息。
 * counterparty 尚未建模，导出时按约定留空。
 */
data class ExportRow(
    @ColumnInfo(name = "group_id") val groupId: String,
    @ColumnInfo(name = "timestamp_text") val timestampText: String,
    @ColumnInfo(name = "semantic_type") val semanticType: SemanticType,
    @ColumnInfo(name = "account_name") val accountName: String,
    @ColumnInfo(name = "account_type") val accountType: AccountType,
    val direction: EntryDirection,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    val category: Category,
    @ColumnInfo(name = "sub_category_id") val subCategoryId: String?,
    @ColumnInfo(name = "project_id") val projectId: String?,
    val note: String,
    @ColumnInfo(name = "linked_group_id") val linkedGroupId: String?,
    @ColumnInfo(name = "balance_after_cents") val balanceAfterCents: Long,
)
