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
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.SemanticType
import com.nicenote.presentation.components.DropdownField
import com.nicenote.presentation.util.parseYuanToCents

private enum class RecordType(val semanticType: SemanticType, val label: String) {
    EXPENSE(SemanticType.EXPENSE, "支出"),
    INCOME(SemanticType.INCOME, "收入"),
    CREDIT_CARD_REPAY(SemanticType.CREDIT_CARD_REPAY, "信用卡还款"),
}

private fun subCategoriesFor(type: RecordType): List<SubCategoryOption> = when (type) {
    RecordType.EXPENSE -> expenseSubCategories
    RecordType.INCOME -> incomeSubCategories
    RecordType.CREDIT_CARD_REPAY -> emptyList()
}

/**
 * 收入/支出/信用卡还款记账全屏 Dialog。
 * 写操作经 ViewModel -> UseCase -> TransactionRepository -> TransactionManager（事务 + 原子校验）。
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
    var selectedCreditCardId by rememberSaveable { mutableStateOf<String?>(null) }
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

    LaunchedEffect(uiState.accounts, recordType) {
        if (recordType == RecordType.CREDIT_CARD_REPAY) {
            val payers = uiState.accounts.filter {
                it.type == AccountType.BANK_DEBIT || it.type == AccountType.CASH
            }
            if (selectedAccountId == null || payers.none { it.id == selectedAccountId }) {
                selectedAccountId = payers.firstOrNull()?.id
            }
            val cards = uiState.accounts.filter { it.type == AccountType.CREDIT }
            if (selectedCreditCardId == null || cards.none { it.id == selectedCreditCardId }) {
                selectedCreditCardId = cards.firstOrNull()?.id
            }
        } else {
            if (selectedAccountId == null ||
                uiState.accounts.none { it.id == selectedAccountId }
            ) {
                selectedAccountId = uiState.accounts.firstOrNull()?.id
            }
        }
    }

    val dismissIfIdle: () -> Unit = {
        if (!uiState.isSaving) {
            viewModel.reset()
            onDismiss()
        }
    }

    val isRepay = recordType == RecordType.CREDIT_CARD_REPAY
    val payerAccounts = uiState.accounts.filter {
        it.type == AccountType.BANK_DEBIT || it.type == AccountType.CASH
    }
    val creditCards = uiState.accounts.filter { it.type == AccountType.CREDIT }
    val subCategories = subCategoriesFor(recordType)
    val selectedSubCategory = subCategories.firstOrNull { it.id == selectedSubCategoryId }
    val selectedAccount = uiState.accounts.firstOrNull { it.id == selectedAccountId }
    val selectedCreditCard = uiState.accounts.firstOrNull { it.id == selectedCreditCardId }

    val amountCents = parseYuanToCents(amountText)
    val amountInvalid = amountText.isNotBlank() && amountCents == null
    val payerBalanceInsufficient = isRepay && amountCents != null &&
        selectedAccount != null && amountCents > selectedAccount.balanceCents
    val debtInsufficient = isRepay && amountCents != null &&
        selectedCreditCard != null && amountCents > selectedCreditCard.balanceCents
    val amountSupportText = when {
        amountInvalid -> "请输入大于 0 且最多两位小数的金额"
        payerBalanceInsufficient -> "金额不能超过付款账户余额"
        debtInsufficient -> "金额不能超过信用卡当前欠款"
        else -> null
    }
    val amountHasError = amountSupportText != null

    val canSave = if (isRepay) {
        amountCents != null && amountCents > 0 &&
            selectedAccount != null &&
            (selectedAccount.type == AccountType.BANK_DEBIT ||
                selectedAccount.type == AccountType.CASH) &&
            selectedCreditCard != null &&
            selectedCreditCard.type == AccountType.CREDIT &&
            !amountHasError && !uiState.isSaving
    } else {
        amountCents != null && amountCents > 0 &&
            selectedAccount != null && selectedSubCategory != null &&
            !uiState.isSaving
    }
    val errorMessage = uiState.errorMessage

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
                                    if (cents != null && accountId != null) {
                                        if (isRepay) {
                                            val creditCardId = selectedCreditCard?.id
                                            if (creditCardId != null) {
                                                viewModel.save(
                                                    RecordInput(
                                                        semanticType = SemanticType.CREDIT_CARD_REPAY,
                                                        accountId = accountId,
                                                        amountCents = cents,
                                                        subCategoryId = null,
                                                        note = note,
                                                        targetAccountId = creditCardId,
                                                    ),
                                                )
                                            }
                                        } else if (selectedSubCategory != null) {
                                            viewModel.save(
                                                RecordInput(
                                                    semanticType = recordType.semanticType,
                                                    accountId = accountId,
                                                    amountCents = cents,
                                                    subCategoryId = selectedSubCategory.id,
                                                    note = note,
                                                ),
                                            )
                                        }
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
                                    val options = subCategoriesFor(type)
                                    if (options.isNotEmpty()) {
                                        selectedSubCategoryId = options.first().id
                                    }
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
                        isError = amountHasError,
                        supportingText = {
                            Text(
                                text = amountSupportText ?: "最多两位小数",
                                color = if (amountHasError) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (isRepay) {
                        DropdownField(
                            label = "付款账户",
                            selected = payerAccounts.firstOrNull { it.id == selectedAccountId },
                            options = payerAccounts,
                            optionLabel = { it.name },
                            onSelected = { selectedAccountId = it.id },
                            enabled = payerAccounts.isNotEmpty() && !uiState.isSaving,
                        )

                        DropdownField(
                            label = "信用卡",
                            selected = creditCards.firstOrNull { it.id == selectedCreditCardId },
                            options = creditCards,
                            optionLabel = { it.name },
                            onSelected = { selectedCreditCardId = it.id },
                            enabled = creditCards.isNotEmpty() && !uiState.isSaving,
                        )

                        if (!uiState.isLoading &&
                            (payerAccounts.isEmpty() || creditCards.isEmpty())
                        ) {
                            Text(
                                text = "需要至少一个借记卡/现金账户和一张信用卡",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    } else {
                        DropdownField(
                            label = "账户",
                            selected = selectedAccount,
                            options = uiState.accounts,
                            optionLabel = { it.name },
                            onSelected = { selectedAccountId = it.id },
                            enabled = uiState.accounts.isNotEmpty() && !uiState.isSaving,
                        )

                        DropdownField(
                            label = "类别",
                            selected = selectedSubCategory,
                            options = subCategories,
                            optionLabel = { it.label },
                            onSelected = { selectedSubCategoryId = it.id },
                            enabled = !uiState.isSaving,
                        )

                        if (!uiState.isLoading && uiState.accounts.isEmpty()) {
                            Text(
                                text = "暂无可选账户，请先添加账户",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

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
