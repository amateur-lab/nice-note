package lab.amateur.note.domain.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeUtilsTest {

    private val utc = ZoneOffset.UTC

    private fun epochMillis(text: String): Long = Instant.parse(text).toEpochMilli()

    @Test
    fun `timestamp text follows BR-11 pattern`() {
        assertEquals(
            "2026-12-04-08-09-10-45",
            TimeUtils.formatTimestampText(
                epochMillis("2026-12-04T08:09:10.456Z"),
                utc,
            ),
        )
    }

    @Test
    fun `timestamp hundredths are truncated and padded`() {
        assertEquals(
            "2026-12-04-08-09-10-00",
            TimeUtils.formatTimestampText(
                epochMillis("2026-12-04T08:09:10.009Z"),
                utc,
            ),
        )
    }

    @Test
    fun `toEpochMillis combines local date and time in the given zone`() {
        assertEquals(
            epochMillis("2026-12-04T00:09:00Z"),
            TimeUtils.toEpochMillis(
                date = LocalDate.of(2026, 12, 4),
                hour = 8,
                minute = 9,
                zone = ZoneId.of("Asia/Shanghai"),
            ),
        )
    }

    @Test
    fun `toLocalDate uses the given zone`() {
        assertEquals(
            LocalDate.of(2026, 12, 5),
            TimeUtils.toLocalDate(
                epochMillis("2026-12-04T16:30:00Z"),
                ZoneId.of("Asia/Shanghai"),
            ),
        )
    }

    @Test
    fun `date group labels cover today yesterday same year and past year`() {
        val today = LocalDate.of(2026, 12, 5)

        assertEquals("今天", TimeUtils.dateGroupLabel(today, today))
        assertEquals("昨天", TimeUtils.dateGroupLabel(LocalDate.of(2026, 12, 4), today))
        assertEquals("11月04日", TimeUtils.dateGroupLabel(LocalDate.of(2026, 11, 4), today))
        assertEquals(
            "2025年12月24日",
            TimeUtils.dateGroupLabel(LocalDate.of(2025, 12, 24), today),
        )
    }

    @Test
    fun `display format keeps minute precision`() {
        assertEquals(
            "2026年12月04日 08:09",
            TimeUtils.formatDateTimeForDisplay(
                epochMillis("2026-12-04T08:09:10.456Z"),
                utc,
            ),
        )
    }
}
