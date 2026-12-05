package lab.amateur.note.data.export

import lab.amateur.note.data.backup.BackupTestFixtures
import lab.amateur.note.data.importer.CsvParser
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvExportWriterTest {

    private val headerIndex: Map<String, Int> =
        CsvExportWriter.HEADER.withIndex().associate { it.value to it.index }

    private fun field(row: List<String>, name: String): String =
        row[headerIndex.getValue(name)]

    private fun dataRows(csv: String): List<List<String>> =
        CsvParser.parse(csv).drop(1).map { it.fields }

    private fun findByType(rows: List<List<String>>, type: String): List<List<String>> =
        rows.filter { field(it, "record_type") == type }

    private fun findById(
        rows: List<List<String>>,
        type: String,
        id: String,
    ): List<String> = rows.single {
        field(it, "record_type") == type && field(it, "id") == id
    }

    @Test
    fun `empty backup starts with utf8 bom and v2 header`() {
        val csv = CsvExportWriter.build(BackupTestFixtures.snapshot())

        assertTrue(csv.startsWith(CsvExportWriter.BOM))
        val header = CsvParser.parse(csv).first().fields
        assertEquals(CsvExportWriter.HEADER, header)
        assertEquals(30, header.size)
    }

    @Test
    fun `bom is written as utf8 bytes ef bb bf`() {
        val bytes = CsvExportWriter.build(BackupTestFixtures.snapshot())
            .toByteArray(Charsets.UTF_8)

        assertArrayEquals(
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()),
            bytes.copyOfRange(0, 3),
        )
    }

    @Test
    fun `meta records version export time and partial flag`() {
        val complete = findByType(dataRows(CsvExportWriter.build(BackupTestFixtures.snapshot())), "META")
            .single()
        assertEquals("2", field(complete, "format_version"))
        assertEquals(BackupTestFixtures.EXPORTED_AT.toString(), field(complete, "exported_at_epoch"))
        assertEquals("false", field(complete, "is_partial"))

        val partialCsv = CsvExportWriter.build(BackupTestFixtures.snapshot(isPartial = true))
        val partial = findByType(dataRows(partialCsv), "META").single()
        assertEquals("true", field(partial, "is_partial"))
    }

    @Test
    fun `account snapshot preserves empty accounts and credit metadata`() {
        val rows = dataRows(CsvExportWriter.build(BackupTestFixtures.snapshot()))

        val bank = findById(rows, "ACCOUNT", BackupTestFixtures.BANK_ACCOUNT_ID)
        assertEquals("工资卡", field(bank, "name"))
        assertEquals("BANK_DEBIT", field(bank, "type"))
        assertEquals("70.00", field(bank, "balance"))
        assertEquals("", field(bank, "credit_limit"))
        assertEquals("true", field(bank, "enabled"))
        assertEquals("1", field(bank, "created_at_epoch"))

        val empty = findById(rows, "ACCOUNT", BackupTestFixtures.EMPTY_ACCOUNT_ID)
        assertEquals("0.00", field(empty, "balance"))

        val card = findById(rows, "ACCOUNT", BackupTestFixtures.CARD_ACCOUNT_ID)
        assertEquals("CREDIT", field(card, "type"))
        assertEquals("500.00", field(card, "balance"))
        assertEquals("5000.00", field(card, "credit_limit"))
        assertEquals("5", field(card, "billing_day"))
        assertEquals("20", field(card, "due_day"))
        assertEquals("false", field(card, "enabled"))
    }

    @Test
    fun `master data keeps unreferenced disabled categories and projects`() {
        val rows = dataRows(CsvExportWriter.build(BackupTestFixtures.snapshot()))

        val unused = findById(rows, "SUB_CATEGORY", BackupTestFixtures.UNUSED_CATEGORY_ID)
        assertEquals("未使用分类", field(unused, "name"))
        assertEquals("EXPENSE", field(unused, "type"))
        assertEquals("false", field(unused, "enabled"))

        val oldProject = findById(rows, "PROJECT", BackupTestFixtures.OLD_PROJECT_ID)
        assertEquals("旧项目", field(oldProject, "name"))
        assertEquals(BackupTestFixtures.FOOD_CATEGORY_ID, field(oldProject, "parent_id"))
        assertEquals("false", field(oldProject, "enabled"))

        val counterparty = findById(
            rows,
            "COUNTERPARTY",
            BackupTestFixtures.COUNTERPARTY_ID,
        )
        assertEquals("张三", field(counterparty, "name"))
        assertEquals("朋友,常联系", field(counterparty, "note"))
    }

    @Test
    fun `group and entry rows carry ids timestamps and balances`() {
        val rows = dataRows(CsvExportWriter.build(BackupTestFixtures.snapshot()))

        val group = findById(rows, "GROUP", BackupTestFixtures.EXPENSE_GROUP_ID)
        assertEquals("2025-10-01-10-00-00-00", field(group, "timestamp_text"))
        assertEquals("1759000000000", field(group, "occurred_at_epoch"))
        assertEquals("EXPENSE", field(group, "semantic_type"))
        assertEquals("EXPENSE", field(group, "category"))
        assertEquals(BackupTestFixtures.FOOD_CATEGORY_ID, field(group, "sub_category_id"))
        assertEquals(BackupTestFixtures.MEAL_PROJECT_ID, field(group, "project_id"))
        assertEquals("午饭", field(group, "note"))

        val receive = findById(rows, "GROUP", BackupTestFixtures.RECEIVE_GROUP_ID)
        assertEquals(BackupTestFixtures.LEND_GROUP_ID, field(receive, "linked_group_id"))

        val entry = rows.single {
            field(it, "record_type") == "ENTRY" &&
                field(it, "group_id") == BackupTestFixtures.EXPENSE_GROUP_ID
        }
        assertEquals(BackupTestFixtures.BANK_ACCOUNT_ID, field(entry, "account_id"))
        assertEquals("CREDIT", field(entry, "direction"))
        assertEquals("30.00", field(entry, "amount"))
        assertEquals("70.00", field(entry, "balance_after"))
    }

    @Test
    fun `debt snapshot preserves settled amount and status`() {
        val rows = dataRows(CsvExportWriter.build(BackupTestFixtures.snapshot()))

        val debt = findById(rows, "DEBT", BackupTestFixtures.DEBT_ID)
        assertEquals(BackupTestFixtures.COUNTERPARTY_ID, field(debt, "parent_id"))
        assertEquals("LEND", field(debt, "direction"))
        assertEquals("500.00", field(debt, "amount"))
        assertEquals("200.00", field(debt, "settled"))
        assertEquals(BackupTestFixtures.LEND_GROUP_ID, field(debt, "group_id"))
        assertEquals("OPEN", field(debt, "status"))
        assertEquals("1810000000000", field(debt, "due_date_epoch"))
        assertEquals("买水果", field(debt, "note"))
    }

    @Test
    fun `fields with comma quote newline or edge spaces are quoted`() {
        assertEquals("plain", CsvExportWriter.escape("plain"))
        assertEquals("\"a,b\"", CsvExportWriter.escape("a,b"))
        assertEquals("\"a\"\"b\"", CsvExportWriter.escape("a\"b"))
        assertEquals("\"a\nb\"", CsvExportWriter.escape("a\nb"))
        assertEquals("\"a\rb\"", CsvExportWriter.escape("a\rb"))
        assertEquals("\" a\"", CsvExportWriter.escape(" a"))
        assertEquals("\"a \"", CsvExportWriter.escape("a "))
    }

    @Test
    fun `rows are separated by crlf`() {
        val csv = CsvExportWriter.build(BackupTestFixtures.snapshot())

        assertTrue(csv.contains(CsvExportWriter.LINE_SEPARATOR))
        val lines = csv.substringAfter(CsvExportWriter.BOM).split(CsvExportWriter.LINE_SEPARATOR)
        assertEquals(CsvExportWriter.HEADER.joinToString(","), lines.first())
        assertEquals("META", lines[1].substringBefore(","))
    }
}
