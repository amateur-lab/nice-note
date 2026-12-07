package lab.amateur.note.presentation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lab.amateur.note.R
import java.time.Instant
import java.time.ZoneOffset

private enum class RangeEndpoint {
    START,
    END,
}

/**
 * DateRangePicker headline 槽位的自定义内容：
 * 一行大字号文本展示 `yyyy-MM-dd - yyyy-MM-dd`，开始/结束日期各自可点击。
 *
 * 点击某个端点会打开快速年月选择对话框；确认后只通过
 * [onDisplayedMonthChange] 更新日历展示月份，不修改已选日期。
 * 起止日期文案由 [startDateMillis]/[endDateMillis] 驱动，选择日期后实时刷新。
 */
@Composable
fun DateRangePickerHeadline(
    startDateMillis: Long?,
    endDateMillis: Long?,
    displayedMonthMillis: Long,
    yearRange: IntRange,
    onDisplayedMonthChange: (monthStartUtcMillis: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickerTarget by rememberSaveable { mutableStateOf<RangeEndpoint?>(null) }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeadlineDate(
            text = startDateMillis?.toIsoDate() ?: stringResource(R.string.date_start),
            onClick = { pickerTarget = RangeEndpoint.START },
        )
        Text(
            text = " - ",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HeadlineDate(
            text = endDateMillis?.toIsoDate() ?: stringResource(R.string.date_end),
            onClick = { pickerTarget = RangeEndpoint.END },
        )
    }

    val target = pickerTarget
    if (target != null) {
        // 优先定位到该端点已选日期所在的月份，未选择时沿用日历当前展示月份。
        val initialMonthMillis = when (target) {
            RangeEndpoint.START -> startDateMillis ?: displayedMonthMillis
            RangeEndpoint.END -> endDateMillis ?: displayedMonthMillis
        }
        val initialMonth = remember(initialMonthMillis) {
            Instant.ofEpochMilli(initialMonthMillis)
                .atZone(ZoneOffset.UTC)
                .toLocalDate()
        }

        YearMonthJumpDialog(
            initialYear = initialMonth.year,
            initialMonth = initialMonth.monthValue,
            yearRange = yearRange,
            onDismiss = { pickerTarget = null },
            onConfirm = { year, month ->
                pickerTarget = null
                onDisplayedMonthChange(utcMonthStartMillis(year, month))
            },
            title = when (target) {
                RangeEndpoint.START -> stringResource(R.string.date_picker_jump_start_month)
                RangeEndpoint.END -> stringResource(R.string.date_picker_jump_end_month)
            },
        )
    }
}

@Composable
private fun HeadlineDate(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Material3 DatePicker 的日期毫秒均为 UTC，这里按 UTC 还原为 yyyy-MM-dd。 */
private fun Long.toIsoDate(): String =
    Instant.ofEpochMilli(this)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .toString()
