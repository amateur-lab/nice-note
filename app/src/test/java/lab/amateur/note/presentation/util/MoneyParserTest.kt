package lab.amateur.note.presentation.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyParserTest {

    @Test
    fun `parses integer yuan`() {
        assertEquals(100L, parseYuanToCents("1"))
    }

    @Test
    fun `parses one decimal place`() {
        assertEquals(50L, parseYuanToCents("0.5"))
    }

    @Test
    fun `parses two decimal places`() {
        assertEquals(12_345L, parseYuanToCents("123.45"))
    }

    @Test
    fun `accepts trailing zeros beyond two decimals`() {
        assertEquals(100L, parseYuanToCents("1.000"))
    }

    @Test
    fun `trims surrounding whitespace`() {
        assertEquals(1_230L, parseYuanToCents(" 12.30 "))
    }

    @Test
    fun `rejects more than two decimal places`() {
        assertNull(parseYuanToCents("1.234"))
    }

    @Test
    fun `rejects negative amount`() {
        assertNull(parseYuanToCents("-1"))
    }

    @Test
    fun `rejects blank and non numeric input`() {
        assertNull(parseYuanToCents(""))
        assertNull(parseYuanToCents("abc"))
    }
}
