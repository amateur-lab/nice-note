package lab.amateur.note.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import lab.amateur.note.R
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 快速年月选择对话框：年份加减 + 12 个月份网格。
 *
 * 只负责选择目标年月，确认后通过 [onConfirm] 返回年份与月份；
 * 调用方据此更新 DatePicker/DateRangePicker 的 displayedMonthMillis，
 * 不修改已选日期。
 */
@Composable
internal fun YearMonthJumpDialog(
    initialYear: Int,
    initialMonth: Int,
    yearRange: IntRange,
    onDismiss: () -> Unit,
    onConfirm: (year: Int, month: Int) -> Unit,
    title: String,
) {
    var selectedYear by rememberSaveable { mutableStateOf(initialYear) }
    var selectedMonth by rememberSaveable { mutableStateOf(initialMonth) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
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
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.date_picker_previous_year),
                        )
                    }
                    Text(
                        text = stringResource(R.string.date_picker_year, selectedYear),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(
                        onClick = { selectedYear += 1 },
                        enabled = selectedYear < yearRange.last,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.date_picker_next_year),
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
                                    text = stringResource(R.string.date_picker_month, month),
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
                Text(text = stringResource(R.string.date_picker_jump))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.common_cancel))
            }
        },
    )
}

/** 目标月份的 UTC 月首毫秒，与 Material3 displayedMonthMillis 的口径一致。 */
internal fun utcMonthStartMillis(year: Int, month: Int): Long =
    LocalDate.of(year, month, 1)
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
