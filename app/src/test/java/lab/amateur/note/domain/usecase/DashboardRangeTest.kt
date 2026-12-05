package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.DashboardRangeOption
import lab.amateur.note.domain.model.DashboardTimeRange
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardRangeTest {

    private val utc = ZoneOffset.UTC

    private fun epochMillis(text: String): Long = Instant.parse(text).toEpochMilli()

    @Test
    fun `this month covers current calendar month`() {
        val (start, end) = resolveDashboardRange(
            timeRange = DashboardTimeRange(DashboardRangeOption.THIS_MONTH),
            nowEpochMillis = epochMillis("2026-12-15T10:00:00Z"),
            zone = utc,
        )

        assertEquals(epochMillis("2026-12-01T00:00:00Z"), start)
        assertEquals(epochMillis("2027-01-01T00:00:00Z"), end)
    }

    @Test
    fun `this year covers current calendar year`() {
        val (start, end) = resolveDashboardRange(
            timeRange = DashboardTimeRange(DashboardRangeOption.THIS_YEAR),
            nowEpochMillis = epochMillis("2026-12-15T10:00:00Z"),
            zone = utc,
        )

        assertEquals(epochMillis("2026-01-01T00:00:00Z"), start)
        assertEquals(epochMillis("2027-01-01T00:00:00Z"), end)
    }

    @Test
    fun `up to now starts unbounded and ends at current time`() {
        val now = epochMillis("2026-12-15T10:00:00Z")
        val (start, end) = resolveDashboardRange(
            timeRange = DashboardTimeRange(DashboardRangeOption.UP_TO_NOW),
            nowEpochMillis = now,
            zone = utc,
        )

        assertEquals(Long.MIN_VALUE, start)
        assertEquals(now, end)
    }

    @Test
    fun `custom range includes the whole end date`() {
        val (start, end) = resolveDashboardRange(
            timeRange = DashboardTimeRange(
                option = DashboardRangeOption.CUSTOM,
                customStartDate = LocalDate.of(2026, 12, 5),
                customEndDate = LocalDate.of(2026, 12, 5),
            ),
            nowEpochMillis = epochMillis("2026-12-15T10:00:00Z"),
            zone = utc,
        )

        assertEquals(epochMillis("2026-12-05T00:00:00Z"), start)
        assertEquals(epochMillis("2026-12-06T00:00:00Z"), end)
    }

    @Test
    fun `invalid custom range falls back to current month`() {
        val (start, end) = resolveDashboardRange(
            timeRange = DashboardTimeRange(
                option = DashboardRangeOption.CUSTOM,
                customStartDate = LocalDate.of(2026, 12, 6),
                customEndDate = LocalDate.of(2026, 12, 5),
            ),
            nowEpochMillis = epochMillis("2026-12-15T10:00:00Z"),
            zone = utc,
        )

        assertEquals(epochMillis("2026-12-01T00:00:00Z"), start)
        assertEquals(epochMillis("2027-01-01T00:00:00Z"), end)
    }
}
