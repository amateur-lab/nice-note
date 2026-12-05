package lab.amateur.note.presentation.debt

import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.model.DebtItem
import lab.amateur.note.domain.model.DebtStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DebtListSortingTest {

    private fun debt(
        id: String,
        counterparty: String,
        direction: DebtDirection = DebtDirection.LEND,
        principalCents: Long = 100_00L,
        settledCents: Long = 0L,
        dueDateEpoch: Long? = null,
    ): DebtItem = DebtItem(
        debtId = id,
        issueGroupId = "group-$id",
        counterpartyId = "counterparty-$counterparty",
        counterpartyName = counterparty,
        direction = direction,
        principalCents = principalCents,
        settledCents = settledCents,
        dueDateEpoch = dueDateEpoch,
        status = DebtStatus.OPEN,
    )

    @Test
    fun `sorts by counterparty then due date`() {
        val uiState = listOf(
            debt(id = "d1", counterparty = "李四", dueDateEpoch = 1_000L),
            debt(id = "d2", counterparty = "张三", dueDateEpoch = 3_000L),
            debt(id = "d3", counterparty = "张三", dueDateEpoch = 2_000L),
        ).toDebtListUiState()

        assertEquals(
            listOf("d3", "d2", "d1"),
            uiState.receivableDebts.map { it.debtId },
        )
    }

    @Test
    fun `debts without due date come last within the same counterparty`() {
        val uiState = listOf(
            debt(id = "d1", counterparty = "张三", dueDateEpoch = null),
            debt(id = "d2", counterparty = "张三", dueDateEpoch = 3_000L),
            debt(id = "d3", counterparty = "张三", dueDateEpoch = 2_000L),
        ).toDebtListUiState()

        assertEquals(
            listOf("d3", "d2", "d1"),
            uiState.receivableDebts.map { it.debtId },
        )
    }

    @Test
    fun `separates receivables and payables and totals remaining amounts`() {
        val uiState = listOf(
            debt(
                id = "r1",
                counterparty = "张三",
                direction = DebtDirection.LEND,
                principalCents = 100_00L,
                settledCents = 40_00L,
            ),
            debt(
                id = "p1",
                counterparty = "李四",
                direction = DebtDirection.BORROW,
                principalCents = 300_00L,
                settledCents = 50_00L,
            ),
            debt(
                id = "r2",
                counterparty = "王五",
                direction = DebtDirection.LEND,
                principalCents = 20_00L,
            ),
        ).toDebtListUiState()

        assertEquals(listOf("r1", "r2"), uiState.receivableDebts.map { it.debtId })
        assertEquals(listOf("p1"), uiState.payableDebts.map { it.debtId })
        assertEquals(80_00L, uiState.receivableCents)
        assertEquals(250_00L, uiState.payableCents)
        assertFalse(uiState.isLoading)
    }
}
