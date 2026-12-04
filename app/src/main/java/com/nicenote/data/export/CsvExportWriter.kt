package com.nicenote.data.export

import com.nicenote.data.local.model.ExportRow
import java.math.BigDecimal

/**
 * CSV 组装（technical-design.md §7、requirements.md FR-07）：
 * - 首行写 UTF-8 BOM（U+FEFF），防止 Excel 打开中文乱码；
 * - 每行一条分录；
 * - 金额以“分”为基准格式化为两位小数字符串，不使用浮点计算；
 * - 字段含逗号、双引号、换行或首尾空白时按 RFC 4180 加引号并转义内部双引号。
 */
object CsvExportWriter {

    const val BOM = "\uFEFF"
    const val LINE_SEPARATOR = "\r\n"

    val HEADER = listOf(
        "group_id",
        "timestamp",
        "semantic_type",
        "account_name",
        "account_type",
        "direction",
        "amount",
        "category",
        "sub_category",
        "project",
        "counterparty",
        "note",
        "linked_group_id",
        "balance_after",
    )

    fun build(
        rows: List<ExportRow>,
        subCategoryNames: Map<String, String> = emptyMap(),
    ): String = buildString {
        append(BOM)
        append(HEADER.joinToString(","))
        rows.forEach { row ->
            append(LINE_SEPARATOR)
            append(buildRow(row, subCategoryNames))
        }
    }

    fun buildRow(
        row: ExportRow,
        subCategoryNames: Map<String, String> = emptyMap(),
    ): String = listOf(
        row.groupId,
        row.timestampText,
        row.semanticType.name,
        row.accountName,
        row.accountType.name,
        row.direction.name,
        formatAmount(row.amountCents),
        row.category.name,
        formatSubCategory(row.subCategoryId, subCategoryNames),
        row.projectId.orEmpty(),
        // counterparty 尚未建模，按约定留空
        "",
        row.note,
        row.linkedGroupId.orEmpty(),
        formatAmount(row.balanceAfterCents),
    ).joinToString(",") { escape(it) }

    /**
     * 金额（分）格式化为两位小数字符串，例如 12345 -> "123.45"。
     * 使用 BigDecimal 精确换算，避免 Float/Double。
     */
    fun formatAmount(cents: Long): String =
        BigDecimal.valueOf(cents, 2).toPlainString()

    /**
     * 保留原始 sub_category_id；存在显示名映射时输出 "id(名称)"，如 "food(饮食)"。
     * 分类名称来自 sub_categories 表，改名后再次导出使用新名称。
     */
    private fun formatSubCategory(
        subCategoryId: String?,
        subCategoryNames: Map<String, String>,
    ): String {
        if (subCategoryId.isNullOrBlank()) return ""
        val label = subCategoryNames[subCategoryId] ?: return subCategoryId
        return "$subCategoryId($label)"
    }

    fun escape(value: String): String {
        val needsQuoting = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' } ||
            value != value.trim()
        return if (needsQuoting) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }
}
