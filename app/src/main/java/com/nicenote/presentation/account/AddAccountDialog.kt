package com.nicenote.presentation.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nicenote.domain.model.AccountType
import com.nicenote.presentation.theme.NiceNoteTheme
import com.nicenote.presentation.util.parseYuanToCents

@Composable
fun AddAccountDialog(
    errorMessage: String?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, initialBalanceCents: Long, type: AccountType) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var balanceText by rememberSaveable { mutableStateOf("0.00") }
    var selectedType by rememberSaveable { mutableStateOf(AccountType.BANK_DEBIT) }

    val initialBalanceCents = parseYuanToCents(balanceText)
    val balanceInvalid = balanceText.isNotBlank() && initialBalanceCents == null
    val canSave = name.isNotBlank() && initialBalanceCents != null && !isSaving

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(text = "新增账户") },
        text = {
            AddAccountForm(
                name = name,
                onNameChange = { name = it },
                balanceText = balanceText,
                onBalanceChange = { balanceText = it },
                balanceInvalid = balanceInvalid,
                selectedType = selectedType,
                onTypeSelected = { selectedType = it },
                errorMessage = errorMessage,
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cents = initialBalanceCents ?: return@TextButton
                    onConfirm(name.trim(), cents, selectedType)
                },
                enabled = canSave,
            ) {
                Text(text = if (isSaving) "保存中…" else "保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(text = "取消")
            }
        },
    )
}

@Composable
private fun AddAccountForm(
    name: String,
    onNameChange: (String) -> Unit,
    balanceText: String,
    onBalanceChange: (String) -> Unit,
    balanceInvalid: Boolean,
    selectedType: AccountType,
    onTypeSelected: (AccountType) -> Unit,
    errorMessage: String?,
) {
    var typeMenuExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text(text = "账户名称") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = balanceText,
            onValueChange = onBalanceChange,
            label = { Text(text = "初始余额（元）") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            isError = balanceInvalid,
            supportingText = if (balanceInvalid) {
                { Text(text = "请输入不小于 0 且最多两位小数的金额") }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
        )

        AccountTypeDropdown(
            selectedType = selectedType,
            expanded = typeMenuExpanded,
            onExpandedChange = { typeMenuExpanded = it },
            onTypeSelected = {
                onTypeSelected(it)
                typeMenuExpanded = false
            },
        )

        if (errorMessage != null) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountTypeDropdown(
    selectedType: AccountType,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onTypeSelected: (AccountType) -> Unit,
) {
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = selectedType.displayName(),
            onValueChange = {},
            readOnly = true,
            label = { Text(text = "账户类型") },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
        ) {
            AccountType.entries.forEach { type ->
                DropdownMenuItem(
                    text = { Text(text = type.displayName()) },
                    onClick = { onTypeSelected(type) },
                )
            }
        }
    }
}

private fun AccountType.displayName(): String = when (this) {
    AccountType.BANK_DEBIT -> "银行借记卡"
    AccountType.CASH -> "现金"
    AccountType.CREDIT -> "银行信用卡"
    AccountType.INVESTMENT -> "投资账户"
}

@Preview(showBackground = true)
@Composable
private fun AddAccountDialogPreview() {
    NiceNoteTheme {
        AddAccountDialog(
            errorMessage = null,
            isSaving = false,
            onDismiss = {},
            onConfirm = { _, _, _ -> },
        )
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun AddAccountFormPreview() {
    NiceNoteTheme {
        Surface(
            modifier = Modifier.padding(24.dp),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            AddAccountForm(
                name = "招商银行借记卡",
                onNameChange = {},
                balanceText = "1000.00",
                onBalanceChange = {},
                balanceInvalid = false,
                selectedType = AccountType.BANK_DEBIT,
                onTypeSelected = {},
                errorMessage = "账户名称已存在",
            )
        }
    }
}
