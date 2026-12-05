package com.nicenote.data.importer

import com.nicenote.data.export.CsvExportWriter
import com.nicenote.data.local.model.ExportRow
import com.nicenote.domain.exception.ImportException
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.util.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class CsvImportParserTest {

    private val firstEpoch = 1_798_761_600_000L
    private val secondEpoch = firstEpoch + 1_000L
    private val thirdEpoch = firstEpoch + 2_000L

    private fun row(
        groupId: String,
        epoch: Long = firstEpoch,
        semanticType: SemanticType,
        category: Category = Category.EXPENSE,
        accountName: String = "现金",
        accountType: AccountType = AccountType.CASH,
        direction: EntryDirection = EntryDirection.CREDIT,
        amountCents: Long = 3_500L,
        subCategoryId: String? = null,
        projectId: String? = null,
        projectName: String? = null,
        note: String = "",
        counterpartyName: String? = null,
        linkedGroupId: String? = null,
        balanceAfterCents: Long = 100_000L,
        dueDateEpoch: Long? = null,
    ) = ExportRow(
        groupId = groupId,
        timestampText = TimeUtils.formatTimestampText(epoch),
        semanticType = semanticType,
        accountName = accountName,
        accountType = accountType,
        direction = direction,
        amountCents = amountCents,
        category = category,
        subCategoryId = subCategoryId,
        projectId = projectId,
        projectName = projectName,
        note = note,
        counterpartyName = counterpartyName,
        linkedGroupId = linkedGroupId,
        balanceAfterCents = balanceAfterCents,
        dueDateEpoch = dueDateEpoch,
    )

    private fun buildCsv(rows: List<ExportRow>): String =
        CsvExportWriter.build(
            rows = rows,
            subCategoryNames = mapOf("food" to "饮食"),
        )

    @Test
    fun `groups entries by group id and keeps stable timestamp order`() {
        val csv = buildCsv(
            listOf(
                row(
                    groupId = "expense-1",
                    epoch = secondEpoch,
                    semanticType = SemanticType.EXPENSE,
                    category = Category.EXPENSE,
                    subCategoryId = "food",
                    projectId = "food_meal",
                    projectName = "正餐",
                    note = "午饭,加蛋",
                ),
                row(
                    groupId = "transfer-1",
                    epoch = firstEpoch,
                    semanticType = SemanticType.TRANSFER,
                    category = Category.TRANSFER,
                    accountName = "银行",
                    accountType = AccountType.BANK_DEBIT,
                    direction = EntryDirection.CREDIT,
                    amountCents = 10_000L,
                ),
                row(
                    groupId = "transfer-1",
                    epoch = firstEpoch,
                    semanticType = SemanticType.TRANSFER,
                    category = Category.TRANSFER,
                    accountName = "现金",
                    accountType = AccountType.CASH,
                    direction = EntryDirection.DEBIT,
                    amountCents = 10_000L,
                ),
            ),
        )

        val parsed = CsvImportParser.parse(csv)

        assertEquals(2, parsed.groups.size)
        assertEquals(3, parsed.entryCount)
        assertEquals("transfer-1", parsed.groups[0].id)
        assertEquals(2, parsed.groups[0].entries.size)
        val expense = parsed.groups[1]
        assertEquals("expense-1", expense.id)
        assertEquals("food", expense.subCategory?.id)
        assertEquals("饮食", expense.subCategory?.name)
        assertEquals("food_meal", expense.project?.id)
        assertEquals("正餐", expense.project?.name)
        assertEquals("午饭,加蛋", expense.note)
    }

    @Test
    fun `parses debt due date and counterparty`() {
        val csv = buildCsv(
            listOf(
                row(
                    groupId = "debt-1",
                    semanticType = SemanticType.DEBT_LEND,
                    category = Category.DEBT_LEND,
                    accountType = AccountType.BANK_DEBIT,
                    counterpartyName = "张三",
                    dueDateEpoch = 1_798_761_600_000L,
                ),
            ),
        )

        val group = CsvImportParser.parse(csv).groups.single()

        assertEquals(SemanticType.DEBT_LEND, group.semanticType)
        assertEquals("张三", group.counterpartyName)
        assertEquals(1_798_761_600_000L, group.dueDateEpoch)
    }

    @Test
    fun `old header without due date is rejected`() {
        val oldHeader = CsvExportWriter.HEADER.dropLast(1).joinToString(",")
        val oldRow = "g-1,2026-12-05-14-30-00-01,EXPENSE,现金,CASH,CREDIT," +
            "35.00,EXPENSE,,,,,1000.00"

        val error = assertThrows(ImportException::class.java) {
            CsvImportParser.parse("$oldHeader\r\n$oldRow\r\n")
        }

        assertEquals(
            "CSV 表头与 NiceNote 导出格式不一致，请使用本应用当前版本导出的 CSV" +
                "（最后一列应为 due_date_epoch）",
            error.message,
        )
    }

    @Test
    fun `inconsistent fields inside one group are rejected`() {
        val csv = buildCsv(
            listOf(
                row(
                    groupId = "g-1",
                    semanticType = SemanticType.EXPENSE,
                    category = Category.EXPENSE,
                    note = "第一行",
                ),
                row(
                    groupId = "g-1",
                    semanticType = SemanticType.EXPENSE,
                    category = Category.EXPENSE,
                    note = "第二行",
                ),
            ),
        )

        val error = assertThrows(ImportException::class.java) {
            CsvImportParser.parse(csv)
        }
        assertEquals(true, error.message?.contains("note") == true)
    }

    @Test
    fun `debt issue without counterparty or due date is rejected`() {
        val csv = buildCsv(
            listOf(
                row(
                    groupId = "debt-1",
                    semanticType = SemanticType.DEBT_LEND,
                    category = Category.DEBT_LEND,
                ),
            ),
        )

        assertThrows(ImportException::class.java) {
            CsvImportParser.parse(csv)
        }
    }

    @Test
    fun `duplicate entry rows in one group are rejected`() {
        val duplicate = row(
            groupId = "g-1",
            semanticType = SemanticType.EXPENSE,
            category = Category.EXPENSE,
        )
        val csv = buildCsv(listOf(duplicate, duplicate))

        assertThrows(ImportException::class.java) {
            CsvImportParser.parse(csv)
        }
    }

    @Test
    fun `empty project stays null`() {
        val csv = buildCsv(
            listOf(
                row(
                    groupId = "g-1",
                    semanticType = SemanticType.EXPENSE,
                    category = Category.EXPENSE,
                    subCategoryId = "food",
                ),
            ),
        )

        val group = CsvImportParser.parse(csv).groups.single()

        assertNull(group.project)
    }
}
