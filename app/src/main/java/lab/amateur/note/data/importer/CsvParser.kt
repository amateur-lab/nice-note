package lab.amateur.note.data.importer

import lab.amateur.note.domain.exception.ImportException

/**
 * 一条 CSV 记录及其起始行号（用于导入错误提示）。
 */
internal data class CsvRecord(
    val lineNumber: Int,
    val fields: List<String>,
)

/**
 * RFC 4180 风格 CSV 解析器：支持 UTF-8 BOM、CRLF/LF、引号包裹、双引号转义与字段内换行。
 * 只负责切分，不解释业务字段。
 */
internal object CsvParser {

    fun parse(text: String): List<CsvRecord> {
        val input = text.removePrefix("\uFEFF")
        val records = mutableListOf<CsvRecord>()
        val fields = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var lineNumber = 1
        var recordStartLine = 1
        var index = 0

        fun endField() {
            fields += current.toString()
            current.clear()
        }

        fun endRecord() {
            endField()
            // 跳过空行；只有逗号的记录仍保留，交由字段数校验报错。
            if (fields.any { it.isNotEmpty() } || fields.size > 1) {
                records += CsvRecord(lineNumber = recordStartLine, fields = fields.toList())
            }
            fields.clear()
            recordStartLine = lineNumber
        }

        while (index < input.length) {
            val char = input[index]
            when {
                char == '"' -> {
                    if (inQuotes && index + 1 < input.length && input[index + 1] == '"') {
                        current.append('"')
                        index++
                    } else {
                        inQuotes = !inQuotes
                    }
                }

                char == ',' && !inQuotes -> endField()

                char == '\r' && !inQuotes -> {
                    if (index + 1 < input.length && input[index + 1] == '\n') {
                        index++
                    }
                    lineNumber++
                    endRecord()
                }

                char == '\n' && !inQuotes -> {
                    lineNumber++
                    endRecord()
                }

                else -> {
                    if (char == '\n') {
                        // 引号内的换行属于字段内容，但仍推进物理行号。
                        lineNumber++
                    }
                    current.append(char)
                }
            }
            index++
        }

        if (inQuotes) {
            throw ImportException("CSV 格式错误：存在未闭合的引号")
        }
        if (current.isNotEmpty() || fields.isNotEmpty()) {
            endRecord()
        }
        return records
    }
}
