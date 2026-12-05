package lab.amateur.note.domain.util

import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * 生成 BR-11 交易组 id：yyyy-MM-dd-HH-mm-ss-ff + 2 位序号。
 * 时间文本统一由 [TimeUtils.formatTimestampText] 生成，进程内序号循环使用。
 */
object TransferGroupIdGenerator {

    private val sequence = AtomicInteger(0)

    data class GeneratedId(
        val id: String,
        val timestampText: String,
    )

    fun generate(occurredAtEpoch: Long): GeneratedId {
        val timestampText = TimeUtils.formatTimestampText(occurredAtEpoch)
        val sequenceText = "%02d".format(
            Locale.US,
            Math.floorMod(sequence.getAndIncrement(), 100),
        )
        return GeneratedId(
            id = timestampText + sequenceText,
            timestampText = timestampText,
        )
    }
}
