package lab.amateur.note.data.export

import java.math.BigDecimal

/**
 * v2 备份 CSV 组装（technical-design.md §7）。
 *
 * 单个 CSV 使用 `record_type` 区分记录类型，首行固定表头：
 * - META：格式版本、导出时间、是否为部分导出；
 * - ACCOUNT / SUB_CATEGORY / PROJECT / COUNTERPARTY：主数据全量快照；
 * - GROUP / ENTRY：交易组与分录，按交易组时间过滤；
 * - DEBT：债务全量快照（本金、已结清、状态），导入时不再重放债务。
 *
 * 金额列统一输出两位小数（底层仍为 Long 分，使用 BigDecimal 精确换算），
 * 便于 Excel 阅读且不引入浮点误差。
 * 首行写 UTF-8 BOM，行分隔符为 CRLF，字段按 RFC 4180 转义。
 */
object CsvExportWriter {

    const val BOM = "\uFEFF"
    const val LINE_SEPARATOR = "\r\n"
    const val FORMAT_VERSION = 2

    val HEADER = listOf(
        "record_type",
        "format_version",
        "exported_at_epoch",
        "is_partial",
        "id",
        "name",
        "type",
        "enabled",
        "balance",
        "credit_limit",
        "billing_day",
        "due_day",
        "created_at_epoch",
        "parent_id",
        "sub_category_id",
        "project_id",
        "group_id",
        "account_id",
        "timestamp_text",
        "occurred_at_epoch",
        "semantic_type",
        "category",
        "direction",
        "amount",
        "settled",
        "balance_after",
        "note",
        "linked_group_id",
        "due_date_epoch",
        "status",
    )

    fun build(snapshot: BackupSnapshot): String = buildString {
        append(BOM)
        append(HEADER.joinToString(","))

        appendRow(
            mapOf(
                "record_type" to "META",
                "format_version" to FORMAT_VERSION.toString(),
                "exported_at_epoch" to snapshot.exportedAtEpoch.toString(),
                "is_partial" to snapshot.isPartial.toString(),
            ),
        )

        snapshot.accounts.forEach { account ->
            appendRow(
                mapOf(
                    "record_type" to "ACCOUNT",
                    "id" to account.id,
                    "name" to account.name,
                    "type" to account.type.name,
                    "enabled" to account.enabled.toString(),
                    "balance" to formatAmount(account.balanceCents),
                    "credit_limit" to account.creditLimitCents
                        ?.let { formatAmount(it) }
                        .orEmpty(),
                    "billing_day" to account.billingDay?.toString().orEmpty(),
                    "due_day" to account.dueDay?.toString().orEmpty(),
                    "created_at_epoch" to account.createdAt.toString(),
                ),
            )
        }

        snapshot.subCategories.forEach { subCategory ->
            appendRow(
                mapOf(
                    "record_type" to "SUB_CATEGORY",
                    "id" to subCategory.id,
                    "name" to subCategory.name,
                    "type" to subCategory.type.name,
                    "enabled" to subCategory.enabled.toString(),
                ),
            )
        }

        snapshot.projects.forEach { project ->
            appendRow(
                mapOf(
                    "record_type" to "PROJECT",
                    "id" to project.id,
                    "name" to project.name,
                    "parent_id" to project.subCategoryId,
                    "enabled" to project.enabled.toString(),
                ),
            )
        }

        snapshot.counterparties.forEach { counterparty ->
            appendRow(
                mapOf(
                    "record_type" to "COUNTERPARTY",
                    "id" to counterparty.id,
                    "name" to counterparty.name,
                    "note" to counterparty.note,
                ),
            )
        }

        snapshot.entries.distinctBy { it.groupId }.forEach { entry ->
            appendRow(
                mapOf(
                    "record_type" to "GROUP",
                    "id" to entry.groupId,
                    "sub_category_id" to entry.subCategoryId.orEmpty(),
                    "project_id" to entry.projectId.orEmpty(),
                    "timestamp_text" to entry.timestampText,
                    "occurred_at_epoch" to entry.occurredAtEpoch.toString(),
                    "semantic_type" to entry.semanticType.name,
                    "category" to entry.category.name,
                    "note" to entry.note,
                    "linked_group_id" to entry.linkedGroupId.orEmpty(),
                ),
            )
        }

        snapshot.entries.forEach { entry ->
            appendRow(
                mapOf(
                    "record_type" to "ENTRY",
                    "group_id" to entry.groupId,
                    "account_id" to entry.accountId,
                    "direction" to entry.direction.name,
                    "amount" to formatAmount(entry.amountCents),
                    "balance_after" to formatAmount(entry.balanceAfterCents),
                ),
            )
        }

        snapshot.debts.forEach { debt ->
            appendRow(
                mapOf(
                    "record_type" to "DEBT",
                    "id" to debt.id,
                    "parent_id" to debt.counterpartyId,
                    "direction" to debt.direction.name,
                    "amount" to formatAmount(debt.principalCents),
                    "settled" to formatAmount(debt.settledCents),
                    "group_id" to debt.issueGroupId,
                    "due_date_epoch" to debt.dueDateEpoch?.toString().orEmpty(),
                    "status" to debt.status.name,
                    "note" to debt.note,
                ),
            )
        }
    }

    private fun StringBuilder.appendRow(values: Map<String, String>) {
        append(LINE_SEPARATOR)
        append(
            HEADER.joinToString(",") { column ->
                escape(values[column].orEmpty())
            },
        )
    }

    /** 金额（分）格式化为两位小数字符串，例如 12345 -> "123.45"。 */
    fun formatAmount(cents: Long): String =
        BigDecimal.valueOf(cents, 2).toPlainString()

    /**
     * RFC 4180：含逗号、双引号、换行/回车或首尾空白的字段加引号并转义内部双引号。
     */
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
