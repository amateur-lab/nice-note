package lab.amateur.note.data.importer

import lab.amateur.note.domain.exception.ImportException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CsvParserTest {

    @Test
    fun `parses crlf records and quoted commas`() {
        val records = CsvParser.parse("a,b\r\nc,\"d,e\"\r\n")

        assertEquals(2, records.size)
        assertEquals(listOf("a", "b"), records[0].fields)
        assertEquals(listOf("c", "d,e"), records[1].fields)
        assertEquals(2, records[1].lineNumber)
    }

    @Test
    fun `strips bom and parses escaped quotes and embedded newlines`() {
        val records = CsvParser.parse("\uFEFFid,note\r\n1,\"a\"\"b\nc\"\r\n")

        assertEquals(listOf("id", "note"), records[0].fields)
        assertEquals(listOf("1", "a\"b\nc"), records[1].fields)
        assertEquals(2, records[1].lineNumber)
    }

    @Test
    fun `skips blank lines`() {
        val records = CsvParser.parse("a,b\r\n\r\nc,d\r\n")

        assertEquals(2, records.size)
        assertEquals(listOf("c", "d"), records[1].fields)
    }

    @Test
    fun `unclosed quote is rejected`() {
        assertThrows(ImportException::class.java) {
            CsvParser.parse("a,\"b")
        }
    }
}
