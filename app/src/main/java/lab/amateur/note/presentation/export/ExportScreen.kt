package lab.amateur.note.presentation.export

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import lab.amateur.note.presentation.theme.NiceNoteTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private enum class DatePickerTarget {
    START,
    END,
}

@Composable
fun ExportRoute(
    viewModel: ExportViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var rangeOption by rememberSaveable { mutableStateOf(ExportRangeOption.ALL) }
    var customStartEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var customEndEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var fileName by rememberSaveable { mutableStateOf(defaultExportFileName()) }

    // SAF 选择器打开期间范围可能跨越进程重建，放 rememberSaveable 保证回调时范围一致。
    var pendingStartEpoch by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingEndEpoch by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingImportUri by rememberSaveable { mutableStateOf<String?>(null) }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            viewModel.export(uri, pendingStartEpoch, pendingEndEpoch)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri.toString()
        }
    }

    val result = uiState.result
    LaunchedEffect(result) {
        when (result) {
            is ExportResult.ExportSuccess -> Toast.makeText(
                context,
                if (result.isPartial) {
                    "部分导出成功，共 ${result.rowCount} 条分录；该文件不能用于恢复"
                } else {
                    "备份导出成功，共 ${result.rowCount} 条分录"
                },
                Toast.LENGTH_LONG,
            ).show()

            is ExportResult.ImportSuccess -> Toast.makeText(
                context,
                "导入成功：${result.groupCount} 个交易组，${result.entryCount} 条分录",
                Toast.LENGTH_LONG,
            ).show()

            is ExportResult.Failure -> Toast.makeText(
                context,
                "操作失败：${result.message}",
                Toast.LENGTH_LONG,
            ).show()

            null -> Unit
        }
        if (result != null) {
            viewModel.consumeResult()
        }
    }

    val importUri = pendingImportUri
    if (importUri != null) {
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            title = { Text(text = "确认导入") },
            text = {
                Text(
                    text = "导入会用备份替换当前账户、分类、往来对象、流水与债务，" +
                        "要求当前账本没有流水或债务；仅支持“全部”范围导出的 v2 备份。" +
                        "是否继续？",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImportUri = null
                        viewModel.startImport(Uri.parse(importUri))
                    },
                ) {
                    Text(text = "开始导入")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportUri = null }) {
                    Text(text = "取消")
                }
            },
        )
    }

    ExportScreen(
        uiState = uiState,
        rangeOption = rangeOption,
        customStartDate = customStartEpochDay?.let(LocalDate::ofEpochDay),
        customEndDate = customEndEpochDay?.let(LocalDate::ofEpochDay),
        fileName = fileName,
        onRangeOptionChange = { rangeOption = it },
        onCustomStartDateChange = { customStartEpochDay = it.toEpochDay() },
        onCustomEndDateChange = { customEndEpochDay = it.toEpochDay() },
        onFileNameChange = { fileName = it },
        onExportClick = { startEpochMillis, endEpochMillis, name ->
            val normalizedName = normalizeExportFileName(name)
            if (normalizedName.isNotEmpty()) {
                pendingStartEpoch = startEpochMillis
                pendingEndEpoch = endEpochMillis
                fileLauncher.launch(normalizedName)
            }
        },
        onImportClick = {
            importLauncher.launch(
                arrayOf(
                    "text/*",
                    "text/csv",
                    "text/comma-separated-values",
                    "application/csv",
                    "application/vnd.ms-excel",
                    "application/octet-stream",
                ),
            )
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(
    uiState: ExportUiState,
    rangeOption: ExportRangeOption,
    customStartDate: LocalDate?,
    customEndDate: LocalDate?,
    fileName: String,
    onRangeOptionChange: (ExportRangeOption) -> Unit,
    onCustomStartDateChange: (LocalDate) -> Unit,
    onCustomEndDateChange: (LocalDate) -> Unit,
    onFileNameChange: (String) -> Unit,
    onExportClick: (
        startEpochMillis: Long?,
        endEpochMillis: Long?,
        fileName: String,
    ) -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var datePickerTarget by rememberSaveable { mutableStateOf<DatePickerTarget?>(null) }
    val isBusy = uiState.isExporting || uiState.isImporting

    val resolvedRange = resolveExportTimeRange(
        option = rangeOption,
        customStartDate = customStartDate,
        customEndDate = customEndDate,
    )
    val customError = if (rangeOption == ExportRangeOption.CUSTOM) {
        customRangeErrorMessage(customStartDate, customEndDate)
    } else {
        null
    }
    val fileNameBlank = fileName.isBlank()
    val canExport = !isBusy && !fileNameBlank && resolvedRange != null

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(title = { Text(text = "导出备份") })
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "导出范围",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportRangeOption.entries.forEach { option ->
                    FilterChip(
                        selected = rangeOption == option,
                        onClick = { onRangeOptionChange(option) },
                        label = { Text(text = option.label) },
                        enabled = !isBusy,
                    )
                }
            }

            if (rangeOption == ExportRangeOption.CUSTOM) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DateField(
                        label = "开始日期",
                        date = customStartDate,
                        onClick = { datePickerTarget = DatePickerTarget.START },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                    )
                    DateField(
                        label = "结束日期",
                        date = customEndDate,
                        onClick = { datePickerTarget = DatePickerTarget.END },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (customError != null) {
                    Text(
                        text = customError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            if (rangeOption != ExportRangeOption.ALL) {
                Text(
                    text = "时间范围导出是部分备份，只包含范围内流水，不能用于导入恢复；" +
                        "完整备份请选择“全部”。",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            OutlinedTextField(
                value = fileName,
                onValueChange = onFileNameChange,
                label = { Text(text = "文件名") },
                singleLine = true,
                isError = fileNameBlank,
                supportingText = {
                    Text(
                        text = if (fileNameBlank) {
                            "请输入文件名"
                        } else {
                            "缺少 .csv 后缀时会自动补全"
                        },
                    )
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = {
                    val range = resolvedRange
                    if (range != null) {
                        onExportClick(
                            range.startEpochMillis,
                            range.endEpochMillis,
                            fileName,
                        )
                    }
                },
                enabled = canExport,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (uiState.isExporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "正在导出…")
                } else {
                    Text(text = "导出")
                }
            }

            if (uiState.isExporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Text(
                text = "CSV 为 NiceNote v2 备份格式（UTF-8 带 BOM）：包含账户、分类、" +
                    "项目、往来对象、债务、交易组与分录；只有“全部”范围的完整备份" +
                    "可以导入恢复。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.size(8.dp))

            Text(
                text = "导入备份",
                style = MaterialTheme.typography.titleMedium,
            )
            OutlinedButton(
                onClick = onImportClick,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "选择 CSV 文件导入")
            }

            if (uiState.isImporting) {
                if (uiState.importTotalGroups > 0) {
                    LinearProgressIndicator(
                        progress = {
                            uiState.importProcessedGroups.toFloat() /
                                uiState.importTotalGroups.toFloat()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "正在导入 ${uiState.importProcessedGroups} / " +
                            "${uiState.importTotalGroups} 个交易组",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "正在解析 CSV…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                text = "仅支持 NiceNote v2 完整备份。导入会用备份替换当前账户、分类、" +
                    "项目、往来对象、流水与债务，并要求当前账本没有流水或债务；" +
                    "旧版 CSV 与时间范围导出的部分备份不能恢复。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    when (datePickerTarget) {
        DatePickerTarget.START -> ExportDatePickerDialog(
            initialDate = customStartDate,
            onDismiss = { datePickerTarget = null },
            onConfirm = { date ->
                onCustomStartDateChange(date)
                datePickerTarget = null
            },
        )

        DatePickerTarget.END -> ExportDatePickerDialog(
            initialDate = customEndDate,
            onDismiss = { datePickerTarget = null },
            onConfirm = { date ->
                onCustomEndDateChange(date)
                datePickerTarget = null
            },
        )

        null -> Unit
    }
}

@Composable
private fun DateField(
    label: String,
    date: LocalDate?,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = date?.format(DateTimeFormatter.ISO_LOCAL_DATE) ?: "请选择",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportDatePickerDialog(
    initialDate: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialDate?.toUtcStartOfDayMillis(),
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        onConfirm(millis.toUtcLocalDate())
                    }
                },
                enabled = datePickerState.selectedDateMillis != null,
            ) {
                Text(text = "确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消")
            }
        },
    ) {
        DatePicker(state = datePickerState)
    }
}

// Material3 DatePicker 以 UTC 零点毫秒表示日期，与本地区间的转换在此显式处理。
private fun LocalDate.toUtcStartOfDayMillis(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Preview(showBackground = true, widthDp = 400, heightDp = 800)
@Composable
private fun ExportScreenPreview() {
    NiceNoteTheme {
        ExportScreen(
            uiState = ExportUiState(),
            rangeOption = ExportRangeOption.ALL,
            customStartDate = null,
            customEndDate = null,
            fileName = "NiceNote_20261205_143000.csv",
            onRangeOptionChange = {},
            onCustomStartDateChange = {},
            onCustomEndDateChange = {},
            onFileNameChange = {},
            onExportClick = { _, _, _ -> },
            onImportClick = {},
        )
    }
}
