package lab.amateur.note.presentation.export

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import lab.amateur.note.domain.usecase.ExportCsvUseCase
import lab.amateur.note.domain.usecase.ImportCsvUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 一次性备份结果，由界面消费后清除，避免重组/旋转时重复提示。
 */
sealed interface ExportResult {
    data class ExportSuccess(
        val rowCount: Int,
        val isPartial: Boolean,
    ) : ExportResult

    data class ImportSuccess(val groupCount: Int, val entryCount: Int) : ExportResult
    data class Failure(val message: String) : ExportResult
}

data class ExportUiState(
    val isExporting: Boolean = false,
    val isImporting: Boolean = false,
    val importProcessedGroups: Int = 0,
    val importTotalGroups: Int = 0,
    val result: ExportResult? = null,
)

@HiltViewModel
class ExportViewModel @Inject constructor(
    private val exportCsv: ExportCsvUseCase,
    private val importCsv: ImportCsvUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExportUiState())
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

    fun export(uri: Uri, startEpochMillis: Long?, endEpochMillis: Long?) {
        val state = _uiState.value
        if (state.isExporting || state.isImporting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, result = null) }
            val isPartial = startEpochMillis != null || endEpochMillis != null
            val result = try {
                ExportResult.ExportSuccess(
                    rowCount = exportCsv(uri, startEpochMillis, endEpochMillis),
                    isPartial = isPartial,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ExportResult.Failure(e.message ?: "导出失败，请重试")
            }
            _uiState.update { it.copy(isExporting = false, result = result) }
        }
    }

    fun startImport(uri: Uri) {
        val state = _uiState.value
        if (state.isExporting || state.isImporting) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isImporting = true,
                    importProcessedGroups = 0,
                    importTotalGroups = 0,
                    result = null,
                )
            }
            val result = try {
                val summary = importCsv(uri) { processed, total ->
                    _uiState.update {
                        it.copy(
                            importProcessedGroups = processed,
                            importTotalGroups = total,
                        )
                    }
                }
                ExportResult.ImportSuccess(
                    groupCount = summary.groupCount,
                    entryCount = summary.entryCount,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ExportResult.Failure(e.message ?: "导入失败，请重试")
            }
            _uiState.update { it.copy(isImporting = false, result = result) }
        }
    }

    fun consumeResult() {
        _uiState.update { it.copy(result = null) }
    }
}
