package com.nicenote.data.importer

import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.SemanticType

/**
 * CSV 中带名称的主数据引用，格式为 "id(名称)" 或仅 "id"。
 * 导入时优先按名称去重，名称缺失时回退到 id。
 */
internal data class NamedRef(
    val id: String?,
    val name: String?,
)

internal data class ImportEntry(
    val lineNumber: Int,
    val accountName: String,
    val accountType: AccountType,
    val direction: EntryDirection,
    val amountCents: Long,
    val balanceAfterCents: Long,
)

/**
 * 按 group_id 聚合后的完整交易组。
 */
internal data class ImportGroup(
    val id: String,
    val firstLineNumber: Int,
    val timestampText: String,
    val occurredAtEpoch: Long,
    val semanticType: SemanticType,
    val category: Category,
    val subCategory: NamedRef?,
    val project: NamedRef?,
    val note: String,
    val counterpartyName: String?,
    val linkedGroupId: String?,
    val dueDateEpoch: Long?,
    val entries: List<ImportEntry>,
)

internal data class ParsedImport(
    val groups: List<ImportGroup>,
    val entryCount: Int,
)
