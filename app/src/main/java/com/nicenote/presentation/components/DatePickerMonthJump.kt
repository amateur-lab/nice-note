package com.nicenote.presentation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * DatePicker / DateRangePicker 顶部的年月快速跳转标题。
 *
 * 点击标题弹出年月选择对话框，确认后把目标月份的 UTC 月首毫秒交给调用方。
 * 调用方直接写入 Material3 的 `state.displayedMonthMillis` 即可让日历跳到该月，
 * 不会改动已选日期，因此开始/结束日期的选择逻辑保持不变。
 *
 * 组件不依赖具体 state 类型，可同时用于 DatePickerState 与 DateRangePickerState，
 * 也可分别用于开始日期、结束日期两个独立选择器。
 *
 * @param displayedMonthMillis 当前展示月份，取自 `state.displayedMonthMillis`。
 * @param yearRange 可选年份范围，取自 `state.yearRange`。
 * @param onDisplayedMonthChange 目标月份的 UTC 月首毫秒。
 */
@Composable
fun DatePickerMonthJumpTitle(
    displayedMonthMillis: Long,
    yearRange: IntRange,
    onDisplayedMonthChange: (monthStartUtcMillis: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayedMonth = remember(displayedMonthMillis) {
        Instant.ofEpochMilli(displayedMonthMillis)
            .atZone(ZoneOffset.UTC)
            .toLocalDate()
    }
    var showPicker by rememberSaveable { mutableStateOf(false) }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { showPicker = true }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${displayedMonth.year}年${displayedMonth.monthValue}月",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Icon(
            imageVector = Icons.Filled.KeyboardArrowDown,
            contentDescription = "快速切换年月",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (showPicker) {
        YearMonthJumpDialog(
            initialYear = displayedMonth.year,
            initialMonth = displayedMonth.monthValue,
            yearRange = yearRange,
            onDismiss = { showPicker = false },
            onConfirm = { year, month ->
                showPicker = false
                onDisplayedMonthChange(utcMonthStartMillis(year, month))
            },
        )
    }
}

@Composable
private fun YearMonthJumpDialog(
    initialYear: Int,
    initialMonth: Int,
    yearRange: IntRange,
    onDismiss: () -> Unit,
    onConfirm: (year: Int, month: Int) -> Unit,
) {
    var selectedYear by rememberSaveable { mutableStateOf(initialYear) }
    var selectedMonth by rememberSaveable { mutableStateOf(initialMonth) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "跳转到年月") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { selectedYear -= 1 },
                        enabled = selectedYear > yearRange.first,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowLeft,
                            contentDescription = "上一年",
                        )
                    }
                    Text(
                        text = "${selectedYear}年",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(
                        onClick = { selectedYear += 1 },
                        enabled = selectedYear < yearRange.last,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowRight,
                            contentDescription = "下一年",
                        )
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(count = 12) { index ->
                        val month = index + 1
                        FilterChip(
                            selected = month == selectedMonth,
                            onClick = { selectedMonth = month },
                            label = {
                                Text(
                                    text = "${month}月",
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selectedYear, selectedMonth) }) {
                Text(text = "跳转")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消")
            }
        },
    )
}

/** 目标月份的 UTC 月首毫秒，与 Material3 displayedMonthMillis 的口径一致。 */
private fun utcMonthStartMillis(year: Int, month: Int): Long =
    LocalDate.of(year, month, 1)
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
