package lab.amateur.note.data.importer

import lab.amateur.note.data.backup.BackupTestFixtures
import lab.amateur.note.data.export.CsvExportWriter
import lab.amateur.note.data.local.model.ExportRow
import lab.amateur.note.domain.exception.ImportException
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.DebtStatus
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.SemanticType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvImportParserTest {

    private val headerIndex: Map<String, Int> =
        CsvExportWriter.HEADER.withIndex().associate { it.value to it.index }

    private fun field(row: List<String>, name: String): String =
        row[headerIndex.getValue(name)]

    private fun recordsOf(csv: String): List<List<String>> =
        CsvParser.parse(csv).map { it.fields }

    private fun csvOf(rows: List<List<String>>): String =
        CsvExportWriter.BOM + rows.joinToString(CsvExportWriter.LINE_SEPARATOR) { row ->
            row.joinToString(",") { value -> CsvExportWriter.escape(value) }
        }

    private fun baseCsv(): String = CsvExportWriter.build(BackupTestFixtures.snapshot())

    @Test
    fun `v2 round trip preserves snapshot including backdated account balance`() {
        val parsed = CsvImportParser.parse(baseCsv())

        assertFalse(parsed.isPartial)
        assertEquals(BackupTestFixtures.EXPORTED_AT, parsed.exportedAtEpoch)

        val bank = parsed.accounts.single { it.id == BackupTestFixtures.BANK_ACCOUNT_ID }
        assertEquals(7_000L, bank.balanceCents)
        val empty = parsed.accounts.single { it.id == BackupTestFixtures.EMPTY_ACCOUNT_ID }
        assertEquals(0L, empty.balanceCents)
        val card = parsed.accounts.single { it.id == BackupTestFixtures.CARD_ACCOUNT_ID }
        assertEquals(AccountType.CREDIT, card.type)
        assertEquals(50_000L, card.balanceCents)
        assertEquals(500_000L, card.creditLimitCents)
        assertEquals(5, card.billingDay)
        assertEquals(20, card.dueDay)
        assertEquals(false, card.enabled)

        val unusedCategory = parsed.subCategories.single {
            it.id == BackupTestFixtures.UNUSED_CATEGORY_ID
        }
        assertEquals("未使用分类", unusedCategory.name)
        assertFalse(unusedCategory.enabled)

        val oldProject = parsed.projects.single { it.id == BackupTestFixtures.OLD_PROJECT_ID }
        assertEquals(BackupTestFixtures.FOOD_CATEGORY_ID, oldProject.subCategoryId)
        assertFalse(oldProject.enabled)

        val counterparty = parsed.counterparties.single()
        assertEquals("朋友,常联系", counterparty.note)

        val debt = parsed.debts.single()
        assertEquals(50_000L, debt.principalCents)
        assertEquals(20_000L, debt.settledCents)
        assertEquals(DebtStatus.OPEN, debt.status)

        assertEquals(4, parsed.groups.size)
        assertEquals(4, parsed.entries.size)
    }

    @Test
    fun `partial backup is parsed and marked partial`() {
        val parsed = CsvImportParser.parse(
            CsvExportWriter.build(BackupTestFixtures.snapshot(isPartial = true)),
        )

        assertTrue(parsed.isPartial)
    }

    @Test
    fun `legacy v1 header is rejected with upgrade message`() {
        val legacyHeader = listOf(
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
            "due_date_epoch",
        ).joinToString(",")
        val legacyRow = "g-1,2026-12-05-14-30-00-01,EXPENSE,现金,CASH,CREDIT," +
            "35.00,EXPENSE,,,,,,1000.00,"

        val error = assertThrows(ImportException::class.java) {
            CsvImportParser.parse("$legacyHeader\r\n$legacyRow\r\n")
        }

        assertTrue(error.message.orEmpty().contains("旧版 CSV"))
    }

    @Test
    fun `unknown header is rejected`() {
        assertThrows(ImportException::class.java) {
            CsvImportParser.parse("foo,bar\r\n1,2\r\n")
        }
    }

    @Test
    fun `entry referencing missing group is rejected`() {
        val rows = recordsOf(baseCsv()).filterNot {
            field(it, "record_type") == "GROUP" &&
                field(it, "id") == BackupTestFixtures.EXPENSE_GROUP_ID
        }

        val error = assertThrows(ImportException::class.java) {
            CsvImportParser.parse(csvOf(rows))
        }
        assertTrue(error.message.orEmpty().contains("分录所属交易组不存在"))
    }

    @Test
    fun `entry referencing missing account is rejected`() {
        val rows = recordsOf(baseCsv()).filterNot {
            field(it, "record_type") == "ACCOUNT" &&
                field(it, "id") == BackupTestFixtures.BANK_ACCOUNT_ID
        }

        val error = assertThrows(ImportException::class.java) {
            CsvImportParser.parse(csvOf(rows))
        }
        assertTrue(error.message.orEmpty().contains("分录所属账户不存在"))
    }

    @Test
    fun `project referencing missing sub category is rejected`() {
        val rows = recordsOf(baseCsv()).filterNot {
            field(it, "record_type") == "SUB_CATEGORY" &&
                field(it, "id") == BackupTestFixtures.FOOD_CATEGORY_ID
        }

        val error = assertThrows(ImportException::class.java) {
            CsvImportParser.parse(csvOf(rows))
        }
        assertTrue(error.message.orEmpty().contains("所属分类不存在"))
    }

    @Test
    fun `duplicate account id is rejected`() {
        val source = recordsOf(baseCsv())
        val bank = source.first {
            field(it, "record_type") == "ACCOUNT" &&
                field(it, "id") == BackupTestFixtures.BANK_ACCOUNT_ID
        }
        val rows = source.toMutableList().apply { add(indexOf(bank), bank) }

        val error = assertThrows(ImportException::class.java) {
            CsvImportParser.parse(csvOf(rows))
        }
        assertTrue(error.message.orEmpty().contains("id 重复"))
    }

    @Test
    fun `debt status inconsistent with settled amount is rejected`() {
        val rows = recordsOf(baseCsv()).map { row ->
            if (field(row, "record_type") == "DEBT") {
                row.toMutableList().apply {
                    this[headerIndex.getValue("status")] = "SETTLED"
                }
            } else {
                row
            }
        }

        val error = assertThrows(ImportException::class.java) {
            CsvImportParser.parse(csvOf(rows))
        }
        assertTrue(error.message.orEmpty().contains("状态与已结清金额不匹配"))
    }

    @Test
    fun `transfer with a single entry is rejected`() {
        val malformed = BackupTestFixtures.snapshot().let { snapshot ->
            snapshot.copy(
                entries = snapshot.entries + ExportRow(
                    groupId = "g-transfer-bad",
                    timestampText = "2026-02-01-10-00-00-00",
                    occurredAtEpoch = 1_770_000_000_000L,
                    semanticType = SemanticType.TRANSFER,
                    category = Category.TRANSFER,
                    subCategoryId = null,
                    projectId = null,
                    note = "",
                    linkedGroupId = null,
                    accountId = BackupTestFixtures.BANK_ACCOUNT_ID,
                    direction = EntryDirection.CREDIT,
                    amountCents = 100L,
                    balanceAfterCents = 6_900L,
                ),
            )
        }

        val error = assertThrows(ImportException::class.java) {
            CsvImportParser.parse(CsvExportWriter.build(malformed))
        }
        assertTrue(error.message.orEmpty().contains("分录数应为 2"))
    }
}
