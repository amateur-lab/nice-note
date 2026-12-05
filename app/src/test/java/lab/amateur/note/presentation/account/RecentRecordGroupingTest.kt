package lab.amateur.note.presentation.account

import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.RecentRecord
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.util.TimeUtils
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentRecordGroupingTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 12, 5)

    private fun record(id: String, date: LocalDate, hour: Int, minute: Int): RecentRecord =
        RecentRecord(
            id = id,
            semanticType = SemanticType.EXPENSE,
            category = Category.EXPENSE,
            subCategoryId = "food",
            note = "",
            occurredAtEpoch = TimeUtils.toEpochMillis(
                date = date,
                hour = hour,
                minute = minute,
                zone = zone,
            ),
            amountCents = 100L,
            accountNames = listOf("现金"),
        )

    @Test
    fun `groups by local date with newest group first and records newest first`() {
        val groups = groupRecentRecordsByDate(
            records = listOf(
                record("a", LocalDate.of(2026, 12, 5), 9, 0),
                record("b", LocalDate.of(2026, 12, 4), 20, 0),
                record("c", LocalDate.of(2026, 12, 5), 18, 0),
                record("d", LocalDate.of(2026, 12, 3), 8, 0),
            ),
            zone = zone,
            today = today,
        )

        assertEquals(listOf("今天", "昨天", "12月03日"), groups.map { it.label })
        assertEquals(listOf("c", "a"), groups[0].records.map { it.id })
        assertEquals(listOf("b"), groups[1].records.map { it.id })
        assertEquals(listOf("d"), groups[2].records.map { it.id })
    }

    @Test
    fun `local date boundary follows the given zone`() {
        // 2026-12-04T16:30Z 在 Asia/Shanghai 已是 2026-12-05 00:30
        val groups = groupRecentRecordsByDate(
            records = listOf(
                RecentRecord(
                    id = "late",
                    semanticType = SemanticType.INCOME,
                    category = Category.INCOME,
                    subCategoryId = null,
                    note = "",
                    occurredAtEpoch = Instant.parse("2026-12-04T16:30:00Z").toEpochMilli(),
                    amountCents = 100L,
                    accountNames = listOf("现金"),
                ),
            ),
            zone = zone,
            today = today,
        )

        assertEquals("今天", groups.single().label)
        assertEquals(LocalDate.of(2026, 12, 5), groups.single().date)
    }
}
