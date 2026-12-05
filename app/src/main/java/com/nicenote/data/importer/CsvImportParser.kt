package com.nicenote.data.importer

import com.nicenote.data.export.CsvExportWriter
import com.nicenote.domain.exception.ImportException
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.util.TimeUtils
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 将 NiceNote 导出的 CSV 解析为按 group_id 聚合的交易组。
 * 只做格式与一致性校验，不做账户/分类/债务的主数据解析。
 */
internal object CsvImportParser {

    private const val COL_GROUP_ID = 0
    private const val COL_TIMESTAMP = 1
    private const val COL_SEMANTIC_TYPE = 2
    private const val COL_ACCOUNT_NAME = 3
    private const val COL_ACCOUNT_TYPE = 4
    private const val COL_DIRECTION = 5
    private const val COL_AMOUNT = 6
    private const val COL_CATEGORY = 7
    private const val COL_SUB_CATEGORY = 8
    private const val COL_PROJECT = 9
    private const val COL_COUNTERPARTY = 10
    private const val COL_NOTE = 11
    private const val COL_LINKED_GROUP_ID = 12
    private const val COL_BALANCE_AFTER = 13
    private const val COL_DUE_DATE = 14

    fun parse(text: String): ParsedImport {
        val records = CsvParser.parse(text)
        if (records.isEmpty()) {
            throw ImportException("CSV 为空，没有可导入的数据")
        }

        val header = records.first()
        if (header.fields != CsvExportWriter.HEADER) {
            throw ImportException(
                "CSV 表头与 NiceNote 导出格式不一致，请使用本应用当前版本导出的 CSV" +
                    "（最后一列应为 due_date_epoch）",
            )
        }

        val rows = records.drop(1).map(::parseRow)
        if (rows.isEmpty()) {
            throw ImportException("CSV 只有表头，没有可导入的数据行")
        }

        val groups = rows
            .groupBy { it.groupId }
            .map { (groupId, groupRows) -> buildGroup(groupId, groupRows) }
            // 事件溯源：按时间升序重放，借出/借入先于后续收款/还款。
            .sortedWith(compareBy<ImportGroup> { it.occurredAtEpoch }.thenBy { it.id })

        return ParsedImport(groups = groups, entryCount = rows.size)
    }

    private fun parseRow(record: CsvRecord): RawRow {
        if (record.fields.size != CsvExportWriter.HEADER.size) {
            throw ImportException(
                "第 ${record.lineNumber} 行字段数为 ${record.fields.size}，" +
                    "应为 ${CsvExportWriter.HEADER.size} 列",
            )
        }
        val fields = record.fields

        val groupId = fields[COL_GROUP_ID].trim()
        if (groupId.isEmpty()) {
            throw ImportException("第 ${record.lineNumber} 行 group_id 为空")
        }
        val accountName = fields[COL_ACCOUNT_NAME].trim()
        if (accountName.isEmpty()) {
            throw ImportException("第 ${record.lineNumber} 行 account_name 为空")
        }

        val timestampText = fields[COL_TIMESTAMP].trim()
        val occurredAtEpoch = try {
            TimeUtils.parseTimestampText(timestampText)
        } catch (e: Exception) {
            throw ImportException(
                "第 ${record.lineNumber} 行 timestamp 格式错误：$timestampText",
            )
        }

        val amountCents = parseCents(fields[COL_AMOUNT], "amount", record.lineNumber)
        if (amountCents <= 0L) {
            throw ImportException("第 ${record.lineNumber} 行 amount 必须大于 0")
        }

        return RawRow(
            lineNumber = record.lineNumber,
            groupId = groupId,
            timestampText = timestampText,
            occurredAtEpoch = occurredAtEpoch,
            semanticType = parseEnum(fields[COL_SEMANTIC_TYPE], "semantic_type", record),
            accountName = accountName,
            accountType = parseEnum(fields[COL_ACCOUNT_TYPE], "account_type", record),
            direction = parseEnum(fields[COL_DIRECTION], "direction", record),
            amountCents = amountCents,
            category = parseEnum(fields[COL_CATEGORY], "category", record),
            subCategory = parseNamedRef(fields[COL_SUB_CATEGORY]),
            project = parseNamedRef(fields[COL_PROJECT]),
            counterpartyName = fields[COL_COUNTERPARTY].trim().takeIf { it.isNotEmpty() },
            note = fields[COL_NOTE],
            linkedGroupId = fields[COL_LINKED_GROUP_ID].trim().takeIf { it.isNotEmpty() },
            balanceAfterCents = parseCents(
                fields[COL_BALANCE_AFTER],
                "balance_after",
                record.lineNumber,
            ),
            dueDateEpoch = parseOptionalLong(fields[COL_DUE_DATE], "due_date_epoch", record),
        )
    }

    private fun buildGroup(groupId: String, rows: List<RawRow>): ImportGroup {
        val first = rows.first()
        rows.forEach { row ->
            if (row.timestampText != first.timestampText) {
                inconsistent(groupId, "timestamp", row.lineNumber)
            }
            if (row.semanticType != first.semanticType) {
                inconsistent(groupId, "semantic_type", row.lineNumber)
            }
            if (row.category != first.category) {
                inconsistent(groupId, "category", row.lineNumber)
            }
            if (row.subCategory != first.subCategory) {
                inconsistent(groupId, "sub_category", row.lineNumber)
            }
            if (row.project != first.project) {
                inconsistent(groupId, "project", row.lineNumber)
            }
            if (row.note != first.note) {
                inconsistent(groupId, "note", row.lineNumber)
            }
            if (row.linkedGroupId != first.linkedGroupId) {
                inconsistent(groupId, "linked_group_id", row.lineNumber)
            }
        }

        val entrySignatures = rows.map { row ->
            listOf(
                row.accountName,
                row.accountType.name,
                row.direction.name,
                row.amountCents,
                row.balanceAfterCents,
            )
        }
        if (entrySignatures.size != entrySignatures.toSet().size) {
            throw ImportException(
                "交易组 $groupId 存在完全重复的分录，CSV 可能被重复拼接，已中止导入",
            )
        }

        val counterparties = rows.mapNotNull { it.counterpartyName }.distinct()
        if (counterparties.size > 1) {
            inconsistent(groupId, "counterparty", rows.first().lineNumber)
        }
        val dueDates = rows.mapNotNull { it.dueDateEpoch }.distinct()
        if (dueDates.size > 1) {
            inconsistent(groupId, "due_date_epoch", rows.first().lineNumber)
        }
        val counterpartyName = counterparties.singleOrNull()
        val dueDateEpoch = dueDates.singleOrNull()

        if (first.semanticType.isDebtType() && rows.size != 1) {
            throw ImportException(
                "交易组 $groupId 的借贷记录必须只有一条分录，当前为 ${rows.size} 条",
            )
        }
        if (first.semanticType == SemanticType.DEBT_LEND ||
            first.semanticType == SemanticType.DEBT_BORROW
        ) {
            if (counterpartyName == null) {
                throw ImportException("交易组 $groupId 缺少往来对象，无法恢复债务")
            }
            if (dueDateEpoch == null || dueDateEpoch <= 0L) {
                throw ImportException("交易组 $groupId 缺少有效约定还款日，无法恢复债务")
            }
        }

        return ImportGroup(
            id = groupId,
            firstLineNumber = first.lineNumber,
            timestampText = first.timestampText,
            occurredAtEpoch = first.occurredAtEpoch,
            semanticType = first.semanticType,
            category = first.category,
            subCategory = first.subCategory,
            project = first.project,
            note = first.note,
            counterpartyName = counterpartyName,
            linkedGroupId = first.linkedGroupId,
            dueDateEpoch = dueDateEpoch,
            entries = rows.map { row ->
                ImportEntry(
                    lineNumber = row.lineNumber,
                    accountName = row.accountName,
                    accountType = row.accountType,
                    direction = row.direction,
                    amountCents = row.amountCents,
                    balanceAfterCents = row.balanceAfterCents,
                )
            },
        )
    }

    private fun parseNamedRef(raw: String): NamedRef? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        val open = value.indexOf('(')
        val close = value.lastIndexOf(')')
        if (open > 0 && close == value.length - 1 && close > open) {
            val id = value.substring(0, open).trim().takeIf { it.isNotEmpty() }
            val name = value.substring(open + 1, close).trim().takeIf { it.isNotEmpty() }
            return NamedRef(id = id, name = name)
        }
        return NamedRef(id = value, name = null)
    }

    private fun parseCents(raw: String, field: String, lineNumber: Int): Long {
        val value: BigDecimal = raw.trim().toBigDecimalOrNull()
            ?: throw ImportException("第 $lineNumber 行 $field 不是有效金额：$raw")
        return try {
            value.movePointRight(2)
                .setScale(0, RoundingMode.UNNECESSARY)
                .longValueExact()
        } catch (e: ArithmeticException) {
            throw ImportException(
                "第 $lineNumber 行 $field 小数位超过两位或数值超出范围：$raw",
            )
        }
    }

    private fun parseOptionalLong(raw: String, field: String, record: CsvRecord): Long? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        return value.toLongOrNull()
            ?: throw ImportException("第 ${record.lineNumber} 行 $field 不是有效时间戳：$raw")
    }

    private inline fun <reified T : Enum<T>> parseEnum(
        raw: String,
        field: String,
        record: CsvRecord,
    ): T = try {
        enumValueOf<T>(raw.trim())
    } catch (e: IllegalArgumentException) {
        throw ImportException("第 ${record.lineNumber} 行 $field 的值无效：$raw")
    }

    private fun SemanticType.isDebtType(): Boolean =
        this == SemanticType.DEBT_LEND ||
            this == SemanticType.DEBT_BORROW ||
            this == SemanticType.DEBT_RECEIVE ||
            this == SemanticType.DEBT_REPAY

    private fun inconsistent(groupId: String, field: String, lineNumber: Int): Nothing =
        throw ImportException(
            "交易组 $groupId 的第 $lineNumber 行 $field 与组内其他行不一致",
        )

    private data class RawRow(
        val lineNumber: Int,
        val groupId: String,
        val timestampText: String,
        val occurredAtEpoch: Long,
        val semanticType: SemanticType,
        val accountName: String,
        val accountType: AccountType,
        val direction: EntryDirection,
        val amountCents: Long,
        val category: Category,
        val subCategory: NamedRef?,
        val project: NamedRef?,
        val counterpartyName: String?,
        val note: String,
        val linkedGroupId: String?,
        val balanceAfterCents: Long,
        val dueDateEpoch: Long?,
    )
}
