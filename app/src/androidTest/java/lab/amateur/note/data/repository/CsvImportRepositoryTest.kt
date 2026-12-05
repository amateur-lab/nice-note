package lab.amateur.note.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import lab.amateur.note.data.backup.ImportBackupFixtures
import lab.amateur.note.data.export.BackupSnapshot
import lab.amateur.note.data.export.CsvExportWriter
import lab.amateur.note.data.local.NiceNoteDatabase
import lab.amateur.note.data.local.entity.AccountEntity
import lab.amateur.note.data.local.entity.CounterpartyEntity
import lab.amateur.note.data.local.entity.ProjectEntity
import lab.amateur.note.data.local.entity.SubCategoryEntity
import lab.amateur.note.domain.exception.ImportException
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.DebtStatus
import lab.amateur.note.domain.model.SubCategoryType
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CsvImportRepositoryTest {

    private lateinit var context: Context
    private lateinit var database: NiceNoteDatabase
    private lateinit var repository: CsvImportRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            NiceNoteDatabase::class.java,
        ).build()
        repository = CsvImportRepositoryImpl(
            context = context,
            database = database,
            accountDao = database.accountDao(),
            subCategoryDao = database.subCategoryDao(),
            projectDao = database.projectDao(),
            counterpartyDao = database.counterpartyDao(),
            transferGroupDao = database.transferGroupDao(),
            ledgerEntryDao = database.ledgerEntryDao(),
            debtDao = database.debtDao(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun importCompleteBackup_restoresSnapshotAndReplacesMasterData() = runBlocking {
        seedExistingData()
        val progress = mutableListOf<Pair<Int, Int>>()

        val summary = repository.importCsv(
            writeBackup(ImportBackupFixtures.snapshot()),
        ) { processed, total ->
            progress += processed to total
        }

        assertEquals(4, summary.groupCount)
        assertEquals(4, summary.entryCount)
        assertEquals(listOf(0 to 4, 4 to 4), progress)

        // 账户按快照恢复：余额、额度、账期、启用状态与空账户都必须保留。
        val accounts = database.accountDao().getAll().associateBy { it.id }
        assertEquals(4, accounts.size)
        assertNull(accounts["old-account"])
        val bank = accounts.getValue(ImportBackupFixtures.BANK_ACCOUNT_ID)
        assertEquals(7_000L, bank.balanceCents)
        val empty = accounts.getValue(ImportBackupFixtures.EMPTY_ACCOUNT_ID)
        assertEquals(0L, empty.balanceCents)
        val card = accounts.getValue(ImportBackupFixtures.CARD_ACCOUNT_ID)
        assertEquals(AccountType.CREDIT, card.type)
        assertEquals(50_000L, card.balanceCents)
        assertEquals(500_000L, card.creditLimitCents)
        assertEquals(5, card.billingDay)
        assertEquals(20, card.dueDay)
        assertFalse(card.enabled)
        val lend = accounts.getValue(ImportBackupFixtures.LEND_ACCOUNT_ID)
        assertEquals(20_000L, lend.balanceCents)

        // 主数据按快照替换：旧的分类/项目/往来对象被清空，未引用/停用项保留。
        assertNull(database.subCategoryDao().getById("old-cat"))
        assertEquals(2, database.subCategoryDao().count())
        val unused = database.subCategoryDao().getById(ImportBackupFixtures.UNUSED_CATEGORY_ID)!!
        assertFalse(unused.enabled)
        assertNull(database.projectDao().getById("old-proj"))
        assertEquals(2, database.projectDao().count())
        assertFalse(
            database.projectDao().getById(ImportBackupFixtures.OLD_PROJECT_ID)!!.enabled,
        )
        assertNull(database.counterpartyDao().getById("old-cp"))
        assertEquals(
            "朋友,常联系",
            database.counterpartyDao().getById(ImportBackupFixtures.COUNTERPARTY_ID)?.note,
        )

        // 交易组、分录与债务快照。
        assertEquals(4, database.transferGroupDao().count())
        assertEquals(4, database.ledgerEntryDao().count())
        val debt = database.debtDao().getAll().single()
        assertEquals(ImportBackupFixtures.DEBT_ID, debt.id)
        assertEquals(50_000L, debt.principalCents)
        assertEquals(20_000L, debt.settledCents)
        assertEquals(DebtStatus.OPEN, debt.status)
        assertEquals(
            ImportBackupFixtures.LEND_GROUP_ID,
            database.transferGroupDao().getById(ImportBackupFixtures.RECEIVE_GROUP_ID)
                ?.linkedGroupId,
        )
        // 收款事件时间早于借出，仍按债务快照恢复，不依赖事件顺序重放。
        val receiveGroup =
            database.transferGroupDao().getById(ImportBackupFixtures.RECEIVE_GROUP_ID)!!
        val lendGroup =
            database.transferGroupDao().getById(ImportBackupFixtures.LEND_GROUP_ID)!!
        assertTrue(receiveGroup.occurredAtEpoch < lendGroup.occurredAtEpoch)
    }

    @Test
    fun partialBackup_isRejectedWithoutChangingExistingData() = runBlocking {
        seedExistingData()

        try {
            repository.importCsv(writeBackup(ImportBackupFixtures.snapshot(isPartial = true)))
            fail("部分备份应被拒绝")
        } catch (e: ImportException) {
            assertTrue(e.message.orEmpty().contains("部分备份"))
        }

        assertTrue(database.accountDao().getById("old-account") != null)
        assertEquals(1, database.subCategoryDao().count())
        assertEquals(0, database.transferGroupDao().count())
    }

    @Test
    fun importWhenLedgerAlreadyHasTransactions_isRejected() = runBlocking {
        repository.importCsv(writeBackup(ImportBackupFixtures.snapshot()))

        try {
            repository.importCsv(writeBackup(ImportBackupFixtures.snapshot()))
            fail("已有流水时再次导入应被拒绝")
        } catch (e: ImportException) {
            assertTrue(e.message.orEmpty().contains("已有流水或债务"))
        }

        assertEquals(4, database.transferGroupDao().count())
        assertEquals(4, database.ledgerEntryDao().count())
    }

    private fun writeBackup(snapshot: BackupSnapshot): Uri {
        val file = File(context.cacheDir, "nicenote-backup-${System.nanoTime()}.csv")
        file.writeText(CsvExportWriter.build(snapshot), Charsets.UTF_8)
        return Uri.fromFile(file)
    }

    private suspend fun seedExistingData() {
        database.accountDao().insert(
            AccountEntity(
                id = "old-account",
                type = AccountType.CASH,
                name = "旧账户",
                balanceCents = 100L,
                creditLimitCents = null,
                billingDay = null,
                dueDay = null,
                enabled = true,
                createdAt = 0L,
            ),
        )
        database.subCategoryDao().insert(
            SubCategoryEntity(
                id = "old-cat",
                name = "旧分类",
                type = SubCategoryType.EXPENSE,
                enabled = true,
            ),
        )
        database.projectDao().insert(
            ProjectEntity(
                id = "old-proj",
                name = "旧项目",
                subCategoryId = "old-cat",
                enabled = true,
            ),
        )
        database.counterpartyDao().insert(
            CounterpartyEntity(
                id = "old-cp",
                name = "旧往来对象",
                note = "",
            ),
        )
    }
}
