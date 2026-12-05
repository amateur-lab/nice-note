package com.nicenote.data.export

import com.nicenote.data.local.model.ExportRow
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.SemanticType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class CsvExportWriterTest {

    private fun row(
        groupId: String = "2026-12-05-14-30-00-01",
        semanticType: SemanticType = SemanticType.EXPENSE,
        accountName: String = "招商银行借记卡",
        accountType: AccountType = AccountType.BANK_DEBIT,
        direction: EntryDirection = EntryDirection.CREDIT,
        amountCents: Long = 3_500L,
        category: Category = Category.EXPENSE,
        subCategoryId: String? = "food",
        projectId: String? = null,
        projectName: String? = null,
        note: String = "午饭",
        counterpartyName: String? = null,
        linkedGroupId: String? = null,
        balanceAfterCents: Long = 120_000L,
        dueDateEpoch: Long? = null,
    ) = ExportRow(
        groupId = groupId,
        timestampText = "2026-12-05-14-30-00-01",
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

    @Test
    fun `empty export starts with utf8 bom and header only`() {
        val expectedHeader = "group_id,timestamp,semantic_type,account_name,account_type," +
            "direction,amount,category,sub_category,project,counterparty,note," +
            "linked_group_id,balance_after,due_date_epoch"

        assertEquals("\uFEFF$expectedHeader", CsvExportWriter.build(emptyList()))
    }

    @Test
    fun `bom is written as utf8 bytes ef bb bf`() {
        val bytes = CsvExportWriter.build(emptyList()).toByteArray(Charsets.UTF_8)

        assertArrayEquals(
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()),
            bytes.copyOfRange(0, 3),
        )
    }

    @Test
    fun `row keeps raw sub category id with label and two decimal amounts`() {
        val csv = CsvExportWriter.build(
            rows = listOf(row()),
            subCategoryNames = mapOf("food" to "饮食"),
        )
        val dataLine = csv.substringAfter(CsvExportWriter.LINE_SEPARATOR)

        assertEquals(
            "2026-12-05-14-30-00-01,2026-12-05-14-30-00-01,EXPENSE," +
                "招商银行借记卡,BANK_DEBIT,CREDIT,35.00,EXPENSE," +
                "food(饮食),,,午饭,,1200.00,",
            dataLine,
        )
    }

    @Test
    fun `unknown sub category id is exported unchanged`() {
        val line = CsvExportWriter.buildRow(
            row(
                semanticType = SemanticType.ADJUSTMENT,
                accountName = "现金",
                accountType = AccountType.CASH,
                direction = EntryDirection.DEBIT,
                amountCents = 5L,
                category = Category.ADJUSTMENT,
                subCategoryId = "custom_cat",
                projectId = "proj-1",
                note = "备注",
                linkedGroupId = "g-0",
                balanceAfterCents = -12_345L,
            ),
            subCategoryNames = mapOf("food" to "饮食"),
        )

        assertEquals(
            "2026-12-05-14-30-00-01,2026-12-05-14-30-00-01,ADJUSTMENT,现金,CASH,DEBIT," +
                "0.05,ADJUSTMENT,custom_cat,proj-1,,备注,g-0,-123.45,",
            line,
        )
    }

    @Test
    fun `empty sub category project and linked group become empty fields`() {
        val line = CsvExportWriter.buildRow(
            row(subCategoryId = null, projectId = null, linkedGroupId = null),
        )

        val fields = splitCsvLine(line)
        assertEquals("", fields[8])
        assertEquals("", fields[9])
        assertEquals("", fields[10])
        assertEquals("", fields[12])
        assertEquals("", fields[14])
    }

    @Test
    fun `project name counterparty and due date are exported`() {
        val line = CsvExportWriter.buildRow(
            row(
                semanticType = SemanticType.DEBT_LEND,
                category = Category.DEBT_LEND,
                direction = EntryDirection.CREDIT,
                projectId = "p-1",
                projectName = "装修",
                counterpartyName = "张三",
                dueDateEpoch = 1_798_761_600_000L,
            ),
            subCategoryNames = mapOf("food" to "饮食"),
        )

        val fields = splitCsvLine(line)
        assertEquals("p-1(装修)", fields[9])
        assertEquals("张三", fields[10])
        assertEquals("1798761600000", fields[14])
    }

    @Test
    fun `fields with comma quote newline or edge spaces are quoted and escaped`() {
        assertEquals("plain", CsvExportWriter.escape("plain"))
        assertEquals("\"a,b\"", CsvExportWriter.escape("a,b"))
        assertEquals("\"a\"\"b\"", CsvExportWriter.escape("a\"b"))
        assertEquals("\"a\nb\"", CsvExportWriter.escape("a\nb"))
        assertEquals("\"a\rb\"", CsvExportWriter.escape("a\rb"))
        assertEquals("\" a\"", CsvExportWriter.escape(" a"))
        assertEquals("\"a \"", CsvExportWriter.escape("a "))
    }

    @Test
    fun `note with comma is quoted in assembled row`() {
        val line = CsvExportWriter.buildRow(
            row = row(note = "午饭,加蛋"),
            subCategoryNames = mapOf("food" to "饮食"),
        )

        assertEquals(
            "2026-12-05-14-30-00-01,2026-12-05-14-30-00-01,EXPENSE," +
                "招商银行借记卡,BANK_DEBIT,CREDIT,35.00,EXPENSE," +
                "food(饮食),,,\"午饭,加蛋\",,1200.00,",
            line,
        )
    }

    @Test
    fun `multiple rows are separated by crlf`() {
        val csv = CsvExportWriter.build(
            listOf(
                row(groupId = "g-1", note = "第一行"),
                row(groupId = "g-2", note = "第二行"),
            ),
        )

        val lines = csv.substringAfter("\uFEFF").split(CsvExportWriter.LINE_SEPARATOR)
        assertEquals(3, lines.size)
        assertEquals("group_id", lines[0].substringBefore(","))
        assertEquals("g-1", lines[1].substringBefore(","))
        assertEquals("g-2", lines[2].substringBefore(","))
    }

    private fun splitCsvLine(line: String): List<String> {
        val fields = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var index = 0
        while (index < line.length) {
            val char = line[index]
            when {
                char == '"' && inQuotes && line.getOrNull(index + 1) == '"' -> {
                    current.append('"')
                    index++
                }

                char == '"' -> inQuotes = !inQuotes
                char == ',' && !inQuotes -> {
                    fields += current.toString()
                    current.clear()
                }

                else -> current.append(char)
            }
            index++
        }
        fields += current.toString()
        return fields
    }
}
