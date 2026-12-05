package com.nicenote.domain.model

/**
 * CSV 导入完成后的统计结果。
 */
data class ImportSummary(
    val groupCount: Int,
    val entryCount: Int,
)
