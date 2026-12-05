package com.nicenote.domain.model

/**
 * v2 备份导入完成后的统计结果。
 */
data class ImportSummary(
    val groupCount: Int,
    val entryCount: Int,
)
