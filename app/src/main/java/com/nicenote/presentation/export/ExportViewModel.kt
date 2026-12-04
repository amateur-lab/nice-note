package com.nicenote.presentation.export

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nicenote.domain.usecase.ExportCsvUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 一次性导出结果，由界面消费后清除，避免重组/旋转时重复提示。
 */
sealed interface ExportResult {
    data class Success(val rowCount: Int) : ExportResult
    data class Failure(val message: String) : ExportResult
}

data class ExportUiState(
    val isExporting: Boolean = false,
    val result: ExportResult? = null,
)

@HiltViewModel
class ExportViewModel @Inject constructor(
    private val exportCsv: ExportCsvUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExportUiState())
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

    fun export(uri: Uri, startEpochMillis: Long?, endEpochMillis: Long?) {
        if (_uiState.value.isExporting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, result = null) }
            val result = try {
                ExportResult.Success(exportCsv(uri, startEpochMillis, endEpochMillis))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ExportResult.Failure(e.message ?: "导出失败，请重试")
            }
            _uiState.update { it.copy(isExporting = false, result = result) }
        }
    }

    fun consumeResult() {
        _uiState.update { it.copy(result = null) }
    }
}
