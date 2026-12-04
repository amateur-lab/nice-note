package com.nicenote.presentation.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nicenote.domain.model.SemanticType
import com.nicenote.presentation.components.DropdownField
import com.nicenote.presentation.util.parseYuanToCents

private enum class RecordType(val semanticType: SemanticType, val label: String) {
    EXPENSE(SemanticType.EXPENSE, "支出"),
    INCOME(SemanticType.INCOME, "收入"),
}

private data class SubCategoryOption(val id: String, val label: String)

// 切片 4 临时写死的类型选项；分类管理切片接入 sub_categories 表后替换
private val expenseSubCategories = listOf(
    SubCategoryOption(id = "food", label = "饮食"),
    SubCategoryOption(id = "transport", label = "交通"),
    SubCategoryOption(id = "shopping", label = "购物"),
    SubCategoryOption(id = "other_expense", label = "其他"),
)

private val incomeSubCategories = listOf(
    SubCategoryOption(id = "salary", label = "工资"),
    SubCategoryOption(id = "bonus", label = "奖金"),
    SubCategoryOption(id = "other_income", label = "其他"),
)

private fun subCategoriesFor(type: RecordType): List<SubCategoryOption> = when (type) {
    RecordType.EXPENSE -> expenseSubCategories
    RecordType.INCOME -> incomeSubCategories
}

/**
 * 收入/支出记账全屏 Dialog。
 * 保存经 RecordEditViewModel -> RecordTransactionUseCase -> TransactionRepository -> TransactionManager。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordEditDialog(
    onDismiss: () -> Unit,
    viewModel: RecordEditViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var recordType by rememberSaveable { mutableStateOf(RecordType.EXPENSE) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var selectedAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedSubCategoryId by rememberSaveable {
        mutableStateOf(expenseSubCategories.first().id)
    }
    var note by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(uiState.saveCompleted) {
        if (uiState.saveCompleted) {
            viewModel.consumeSaveCompleted()
            onDismiss()
        }
    }

    LaunchedEffect(uiState.accounts) {
        if (selectedAccountId == null || uiState.accounts.none { it.id == selectedAccountId }) {
            selectedAccountId = uiState.accounts.firstOrNull()?.id
        }
    }

    val dismissIfIdle: () -> Unit = {
        if (!uiState.isSaving) {
            viewModel.reset()
            onDismiss()
        }
    }

    val subCategories = subCategoriesFor(recordType)
    val selectedSubCategory = subCategories.firstOrNull { it.id == selectedSubCategoryId }
    val amountCents = parseYuanToCents(amountText)
    val amountInvalid = amountText.isNotBlank() && amountCents == null
    val errorMessage = uiState.errorMessage
    val canSave = amountCents != null && amountCents > 0 &&
        selectedAccountId != null && selectedSubCategory != null && !uiState.isSaving

    Dialog(
        onDismissRequest = dismissIfIdle,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text(text = "记一笔") },
                        navigationIcon = {
                            IconButton(
                                onClick = dismissIfIdle,
                                enabled = !uiState.isSaving,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "关闭",
                                )
                            }
                        },
                        actions = {
                            TextButton(
                                onClick = {
                                    val cents = amountCents
                                    val accountId = selectedAccountId
                                    val subCategory = selectedSubCategory
                                    if (cents != null && accountId != null && subCategory != null) {
                                        viewModel.save(
                                            RecordInput(
                                                semanticType = recordType.semanticType,
                                                accountId = accountId,
                                                amountCents = cents,
                                                subCategoryId = subCategory.id,
                                                note = note,
                                            ),
                                        )
                                    }
                                },
                                enabled = canSave,
                            ) {
                                Text(text = if (uiState.isSaving) "保存中…" else "保存")
                            }
                        },
                    )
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RecordType.entries.forEach { type ->
                            FilterChip(
                                selected = recordType == type,
                                onClick = {
                                    recordType = type
                                    selectedSubCategoryId = subCategoriesFor(type).first().id
                                },
                                label = { Text(text = type.label) },
                                enabled = !uiState.isSaving,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text(text = "金额（元）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = amountInvalid,
                        supportingText = if (amountInvalid) {
                            { Text(text = "请输入大于 0 且最多两位小数的金额") }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    DropdownField(
                        label = "账户",
                        selected = uiState.accounts.firstOrNull { it.id == selectedAccountId },
                        options = uiState.accounts,
                        optionLabel = { it.name },
                        onSelected = { selectedAccountId = it.id },
                        enabled = uiState.accounts.isNotEmpty() && !uiState.isSaving,
                    )

                    if (!uiState.isLoading && uiState.accounts.isEmpty()) {
                        Text(
                            text = "暂无可选账户，请先添加账户",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    DropdownField(
                        label = "类别",
                        selected = selectedSubCategory,
                        options = subCategories,
                        optionLabel = { it.label },
                        onSelected = { selectedSubCategoryId = it.id },
                        enabled = !uiState.isSaving,
                    )

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text(text = "备注（可选）") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (errorMessage != null) {
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}
