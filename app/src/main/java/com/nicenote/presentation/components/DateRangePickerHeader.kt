package com.nicenote.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneOffset

private enum class RangeEndpoint {
    START,
    END,
}

/**
 * DateRangePicker 的自定义顶部：左右两个可点击的起止日期字段。
 *
 * 点击任一端点会打开快速年月选择对话框；确认后只通过
 * [onDisplayedMonthChange] 更新日历展示月份，不修改已选日期。
 * 起止日期文案由 [startDateMillis]/[endDateMillis] 驱动，选择日期后实时刷新。
 */
@Composable
fun DateRangePickerHeader(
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
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EndpointField(
            label = "开始时间",
            value = startDateMillis?.toIsoDate() ?: "开始日期",
            onClick = { pickerTarget = RangeEndpoint.START },
            modifier = Modifier.weight(1f),
        )
        EndpointField(
            label = "结束时间",
            value = endDateMillis?.toIsoDate() ?: "结束日期",
            onClick = { pickerTarget = RangeEndpoint.END },
            modifier = Modifier.weight(1f),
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
                RangeEndpoint.START -> "跳转到开始月份"
                RangeEndpoint.END -> "跳转到结束月份"
            },
        )
    }
}

@Composable
private fun EndpointField(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Material3 DatePicker 的日期毫秒均为 UTC，这里按 UTC 还原为 yyyy-MM-dd。 */
private fun Long.toIsoDate(): String =
    Instant.ofEpochMilli(this)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .toString()
