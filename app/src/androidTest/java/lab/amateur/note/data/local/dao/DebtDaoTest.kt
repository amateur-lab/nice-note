package lab.amateur.note.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import lab.amateur.note.data.local.NiceNoteDatabase
import lab.amateur.note.data.local.entity.CounterpartyEntity
import lab.amateur.note.data.local.entity.DebtEntity
import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.model.DebtStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DebtDaoTest {

    private lateinit var database: NiceNoteDatabase
    private lateinit var debtDao: DebtDao
    private lateinit var counterpartyDao: CounterpartyDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            NiceNoteDatabase::class.java,
        ).build()
        debtDao = database.debtDao()
        counterpartyDao = database.counterpartyDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun settle_partialThenFull_transitionsStatus() = runBlocking {
        insertCounterparty("cp-1", "张三")
        insertDebt(id = "debt-1", counterpartyId = "cp-1", direction = DebtDirection.LEND)

        assertEquals(1, debtDao.settle("debt-1", DebtDirection.LEND, 4_000L))
        assertEquals(4_000L, debtDao.getById("debt-1")?.settledCents)
        assertEquals(DebtStatus.OPEN, debtDao.getById("debt-1")?.status)

        assertEquals(0, debtDao.settle("debt-1", DebtDirection.LEND, 7_000L))
        assertEquals(4_000L, debtDao.getById("debt-1")?.settledCents)

        assertEquals(1, debtDao.settle("debt-1", DebtDirection.LEND, 6_000L))
        assertEquals(10_000L, debtDao.getById("debt-1")?.settledCents)
        assertEquals(DebtStatus.SETTLED, debtDao.getById("debt-1")?.status)

        assertEquals(0, debtDao.settle("debt-1", DebtDirection.LEND, 1L))
    }

    @Test
    fun settle_wrongDirection_isRejected() = runBlocking {
        insertCounterparty("cp-1", "张三")
        insertDebt(id = "debt-1", counterpartyId = "cp-1", direction = DebtDirection.LEND)

        assertEquals(0, debtDao.settle("debt-1", DebtDirection.BORROW, 1_000L))
        assertEquals(0L, debtDao.getById("debt-1")?.settledCents)
    }

    @Test
    fun unsettle_restoresOpenStatusAndGuardsOverrun() = runBlocking {
        insertCounterparty("cp-1", "张三")
        insertDebt(id = "debt-1", counterpartyId = "cp-1", direction = DebtDirection.LEND)
        debtDao.settle("debt-1", DebtDirection.LEND, 10_000L)

        assertEquals(0, debtDao.unsettle("debt-1", 10_001L))
        assertEquals(1, debtDao.unsettle("debt-1", 4_000L))
        assertEquals(6_000L, debtDao.getById("debt-1")?.settledCents)
        assertEquals(DebtStatus.OPEN, debtDao.getById("debt-1")?.status)
    }

    @Test
    fun updateIssuedDebt_guardsPrincipalBelowSettled() = runBlocking {
        insertCounterparty("cp-1", "张三")
        insertCounterparty("cp-2", "李四")
        insertDebt(id = "debt-1", counterpartyId = "cp-1", direction = DebtDirection.LEND)
        debtDao.settle("debt-1", DebtDirection.LEND, 6_000L)

        assertEquals(
            0,
            debtDao.updateIssuedDebt(
                debtId = "debt-1",
                counterpartyId = "cp-2",
                principalCents = 5_000L,
                dueDateEpoch = 2_000L,
                note = "改小",
            ),
        )
        assertEquals(10_000L, debtDao.getById("debt-1")?.principalCents)

        assertEquals(
            1,
            debtDao.updateIssuedDebt(
                debtId = "debt-1",
                counterpartyId = "cp-2",
                principalCents = 12_000L,
                dueDateEpoch = 2_000L,
                note = "改大",
            ),
        )
        val updated = debtDao.getById("debt-1")!!
        assertEquals("cp-2", updated.counterpartyId)
        assertEquals(12_000L, updated.principalCents)
        assertEquals(6_000L, updated.settledCents)
        assertEquals(2_000L, updated.dueDateEpoch)
        assertEquals(DebtStatus.OPEN, updated.status)
    }

    @Test
    fun observeOpenTotals_aggregatesOnlyOpenRemainingDebts() = runBlocking {
        insertCounterparty("cp-1", "张三")
        insertCounterparty("cp-2", "李四")
        insertDebt(
            id = "lend-open",
            counterpartyId = "cp-1",
            direction = DebtDirection.LEND,
            principalCents = 10_000L,
        )
        debtDao.settle("lend-open", DebtDirection.LEND, 4_000L)
        insertDebt(
            id = "lend-settled",
            counterpartyId = "cp-1",
            direction = DebtDirection.LEND,
            principalCents = 3_000L,
        )
        debtDao.settle("lend-settled", DebtDirection.LEND, 3_000L)
        insertDebt(
            id = "borrow-open",
            counterpartyId = "cp-2",
            direction = DebtDirection.BORROW,
            principalCents = 5_000L,
        )

        val totals = debtDao.observeOpenTotals().first()
        val lend = totals.first { it.direction == DebtDirection.LEND }
        val borrow = totals.first { it.direction == DebtDirection.BORROW }
        assertEquals(6_000L, lend.totalCents)
        assertEquals(1, lend.debtCount)
        assertEquals(5_000L, borrow.totalCents)
        assertEquals(1, borrow.debtCount)
    }

    @Test
    fun observeOpenDebts_joinsCounterpartyAndExcludesSettled() = runBlocking {
        insertCounterparty("cp-1", "张三")
        insertDebt(
            id = "lend-open",
            counterpartyId = "cp-1",
            direction = DebtDirection.LEND,
            principalCents = 10_000L,
        )
        debtDao.settle("lend-open", DebtDirection.LEND, 4_000L)
        insertDebt(
            id = "lend-settled",
            counterpartyId = "cp-1",
            direction = DebtDirection.LEND,
            principalCents = 2_000L,
        )
        debtDao.settle("lend-settled", DebtDirection.LEND, 2_000L)

        val rows = debtDao.observeOpenDebts().first()
        assertEquals(1, rows.size)
        assertEquals("lend-open", rows.single().id)
        assertEquals("张三", rows.single().counterpartyName)
        assertEquals(10_000L, rows.single().principalCents)
        assertEquals(4_000L, rows.single().settledCents)
    }

    @Test
    fun getByIssueGroupId_returnsDebtOrNull() = runBlocking {
        insertCounterparty("cp-1", "张三")
        insertDebt(id = "debt-1", counterpartyId = "cp-1", direction = DebtDirection.LEND)

        assertEquals("debt-1", debtDao.getByIssueGroupId("issue-debt-1")?.id)
        assertNull(debtDao.getByIssueGroupId("missing"))
    }

    private suspend fun insertCounterparty(id: String, name: String) {
        counterpartyDao.insert(
            CounterpartyEntity(id = id, name = name, note = ""),
        )
    }

    private suspend fun insertDebt(
        id: String,
        counterpartyId: String,
        direction: DebtDirection,
        principalCents: Long = 10_000L,
    ) {
        debtDao.insert(
            DebtEntity(
                id = id,
                counterpartyId = counterpartyId,
                direction = direction,
                principalCents = principalCents,
                settledCents = 0L,
                dueDateEpoch = 1_800_000_000_000L,
                issueGroupId = "issue-$id",
                status = DebtStatus.OPEN,
                note = "",
            ),
        )
    }
}
