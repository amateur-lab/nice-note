package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.DashboardData
import lab.amateur.note.domain.model.DashboardRangeOption
import lab.amateur.note.domain.model.DashboardTimeRange
import lab.amateur.note.domain.model.PeriodSummary
import lab.amateur.note.domain.repository.DashboardRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class GetDashboardUseCaseTest {

    private val utc = ZoneOffset.UTC

    @Test
    fun `expense and investment ranges are resolved independently`() {
        runBlocking {
            val repository = CapturingDashboardRepository()
            val useCase = GetDashboardUseCase(repository)
            val now = epochMillis("2026-12-15T10:00:00Z")

            useCase(
                timeRange = DashboardTimeRange(DashboardRangeOption.THIS_MONTH),
                investmentTimeRange = DashboardTimeRange(
                    option = DashboardRangeOption.CUSTOM,
                    customStartDate = LocalDate.of(2025, 1, 1),
                    customEndDate = LocalDate.of(2025, 12, 31),
                ),
                nowEpochMillis = now,
                zone = utc,
            ).first()

            assertEquals(
                epochMillis("2026-12-01T00:00:00Z") to epochMillis("2027-01-01T00:00:00Z"),
                repository.lastExpenseRange,
            )
            assertEquals(
                epochMillis("2025-01-01T00:00:00Z") to epochMillis("2026-01-01T00:00:00Z"),
                repository.lastInvestmentRange,
            )
        }
    }

    @Test
    fun `investment range defaults to current month like expense range`() {
        runBlocking {
            val repository = CapturingDashboardRepository()
            val useCase = GetDashboardUseCase(repository)

            useCase(
                nowEpochMillis = epochMillis("2026-12-15T10:00:00Z"),
                zone = utc,
            ).first()

            assertEquals(repository.lastExpenseRange, repository.lastInvestmentRange)
        }
    }

    private fun epochMillis(text: String): Long = Instant.parse(text).toEpochMilli()
}

private class CapturingDashboardRepository : DashboardRepository {

    var lastExpenseRange: Pair<Long, Long>? = null
    var lastInvestmentRange: Pair<Long, Long>? = null

    override fun observeDashboard(
        startEpoch: Long,
        endEpoch: Long,
        investmentStartEpoch: Long,
        investmentEndEpoch: Long,
    ): Flow<DashboardData> {
        lastExpenseRange = startEpoch to endEpoch
        lastInvestmentRange = investmentStartEpoch to investmentEndEpoch
        return flowOf(
            DashboardData(
                accounts = emptyList(),
                periodSummary = PeriodSummary(incomeCents = 0, expenseCents = 0),
                expenseCategories = emptyList(),
                incomeCategories = emptyList(),
            ),
        )
    }
}
