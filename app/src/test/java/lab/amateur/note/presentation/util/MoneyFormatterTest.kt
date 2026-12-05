package lab.amateur.note.presentation.util

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyFormatterTest {

    @Test
    fun `zero has two decimals`() {
        assertEquals("0.00", formatCents(0L))
    }

    @Test
    fun `less than one yuan keeps two decimals`() {
        assertEquals("0.05", formatCents(5L))
    }

    @Test
    fun `whole yuan keeps two decimals`() {
        assertEquals("1.00", formatCents(100L))
    }

    @Test
    fun `regular amount`() {
        assertEquals("123.45", formatCents(12_345L))
    }

    @Test
    fun `negative amount`() {
        assertEquals("-123.45", formatCents(-12_345L))
    }
}
