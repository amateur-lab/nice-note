package com.nicenote.domain.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * 生成 BR-11 交易组 id：yyyy-MM-dd-HH-mm-ss-ff + 2 位序号。
 * 进程内序号循环使用，配合毫秒级时间戳避免冲突。
 */
object TransferGroupIdGenerator {

    private val sequence = AtomicInteger(0)

    data class GeneratedId(
        val id: String,
        val timestampText: String,
    )

    fun generate(occurredAtEpoch: Long): GeneratedId {
        val timestampText = formatTimestamp(occurredAtEpoch)
        val sequenceText = "%02d".format(
            Locale.US,
            Math.floorMod(sequence.getAndIncrement(), 100),
        )
        return GeneratedId(
            id = timestampText + sequenceText,
            timestampText = timestampText,
        )
    }

    private fun formatTimestamp(epochMillis: Long): String {
        val secondsPart = SimpleDateFormat("yyyy-MM-dd-HH-mm-ss", Locale.US)
            .format(Date(epochMillis))
        val hundredths = ((epochMillis % 1_000) / 10).toInt()
        return "$secondsPart-${"%02d".format(Locale.US, hundredths)}"
    }
}
