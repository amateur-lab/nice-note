package lab.amateur.note.presentation.export

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExportRangeTest {

    private val utc = ZoneOffset.UTC

    private fun epochMillis(text: String): Long =
        Instant.parse(text).toEpochMilli()

    @Test
    fun `all exports without bounds`() {
        val range = resolveExportTimeRange(
            option = ExportRangeOption.ALL,
            customStartDate = null,
            customEndDate = null,
            nowEpochMillis = epochMillis("2026-12-15T10:00:00Z"),
            zone = utc,
        )

        assertEquals(ExportTimeRange(null, null), range)
    }

    @Test
    fun `this month covers current calendar month`() {
        val range = resolveExportTimeRange(
            option = ExportRangeOption.THIS_MONTH,
            customStartDate = null,
            customEndDate = null,
            nowEpochMillis = epochMillis("2026-12-15T10:00:00Z"),
            zone = utc,
        )

        assertEquals(
            ExportTimeRange(
                startEpochMillis = epochMillis("2026-12-01T00:00:00Z"),
                endEpochMillis = epochMillis("2027-01-01T00:00:00Z"),
            ),
            range,
        )
    }

    @Test
    fun `custom range includes the whole end date`() {
        val range = resolveExportTimeRange(
            option = ExportRangeOption.CUSTOM,
            customStartDate = LocalDate.of(2026, 12, 5),
            customEndDate = LocalDate.of(2026, 12, 5),
            zone = utc,
        )

        assertEquals(
            ExportTimeRange(
                startEpochMillis = epochMillis("2026-12-05T00:00:00Z"),
                endEpochMillis = epochMillis("2026-12-06T00:00:00Z"),
            ),
            range,
        )
    }

    @Test
    fun `custom range requires both dates`() {
        assertNull(
            resolveExportTimeRange(
                option = ExportRangeOption.CUSTOM,
                customStartDate = LocalDate.of(2026, 12, 5),
                customEndDate = null,
                zone = utc,
            ),
        )
    }

    @Test
    fun `custom range rejects start after end`() {
        assertNull(
            resolveExportTimeRange(
                option = ExportRangeOption.CUSTOM,
                customStartDate = LocalDate.of(2026, 12, 6),
                customEndDate = LocalDate.of(2026, 12, 5),
                zone = utc,
            ),
        )
    }

    @Test
    fun `custom range error messages`() {
        assertEquals(
            "请选择起止日期",
            customRangeErrorMessage(LocalDate.of(2026, 12, 5), null),
        )
        assertEquals(
            "开始日期不能晚于结束日期",
            customRangeErrorMessage(
                LocalDate.of(2026, 12, 6),
                LocalDate.of(2026, 12, 5),
            ),
        )
        assertNull(
            customRangeErrorMessage(
                LocalDate.of(2026, 12, 5),
                LocalDate.of(2026, 12, 6),
            ),
        )
    }

    @Test
    fun `default file name follows pattern`() {
        assertEquals(
            "NiceNote_20261205_143000.csv",
            defaultExportFileName(LocalDateTime.of(2026, 12, 5, 14, 30, 0)),
        )
    }

    @Test
    fun `normalize file name trims and appends csv suffix`() {
        assertEquals("", normalizeExportFileName("   "))
        assertEquals("abc.csv", normalizeExportFileName("abc"))
        assertEquals("abc.csv", normalizeExportFileName(" abc.csv "))
        assertEquals("ABC.CSV", normalizeExportFileName("ABC.CSV"))
    }
}
