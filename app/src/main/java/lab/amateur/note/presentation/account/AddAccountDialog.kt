package lab.amateur.note.presentation.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import lab.amateur.note.R
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.presentation.components.DropdownField
import lab.amateur.note.presentation.theme.NiceNoteTheme
import lab.amateur.note.presentation.util.formatCents
import lab.amateur.note.presentation.util.parseYuanToCents

private val dayOptions = (1..28).toList()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAccountDialog(
    errorMessage: String?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        initialBalanceCents: Long,
        type: AccountType,
        creditLimitCents: Long?,
        billingDay: Int?,
        dueDay: Int?,
    ) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var balanceText by rememberSaveable { mutableStateOf("0.00") }
    var selectedType by rememberSaveable { mutableStateOf(AccountType.BANK_DEBIT) }
    var creditLimitText by rememberSaveable { mutableStateOf("") }
    var billingDay by rememberSaveable { mutableStateOf<Int?>(null) }
    var dueDay by rememberSaveable { mutableStateOf<Int?>(null) }
    var typeMenuExpanded by remember { mutableStateOf(false) }

    val isCreditCard = selectedType == AccountType.CREDIT
    val initialBalanceCents = parseYuanToCents(balanceText)
    val balanceInvalid = balanceText.isNotBlank() && initialBalanceCents == null
    val creditLimitCents = parseYuanToCents(creditLimitText)
    val creditLimitInvalid =
        isCreditCard && creditLimitText.isNotBlank() && creditLimitCents == null
    // BR-03：信用卡初始欠款同样不能超过额度。
    val creditLimitTooLow = isCreditCard && creditLimitCents != null &&
        initialBalanceCents != null && creditLimitCents < initialBalanceCents
    val creditInfoComplete = !isCreditCard ||
        (creditLimitCents != null && billingDay != null && dueDay != null)
    val canSave = name.isNotBlank() && initialBalanceCents != null &&
        creditInfoComplete && !creditLimitTooLow && !isSaving

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(text = stringResource(R.string.account_add_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(text = stringResource(R.string.account_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    label = {
                        Text(
                            text = stringResource(
                                if (isCreditCard) {
                                    R.string.account_initial_debt_yuan
                                } else {
                                    R.string.account_initial_balance_yuan
                                },
                            ),
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = balanceInvalid,
                    supportingText = if (balanceInvalid) {
                        { Text(text = stringResource(R.string.account_amount_invalid)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                ExposedDropdownMenuBox(
                    expanded = typeMenuExpanded,
                    onExpandedChange = { typeMenuExpanded = it },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = selectedType.displayName(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(text = stringResource(R.string.account_type)) },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                    )
                    ExposedDropdownMenu(
                        expanded = typeMenuExpanded,
                        onDismissRequest = { typeMenuExpanded = false },
                    ) {
                        AccountType.entries.forEach { type ->
                            DropdownMenuItem(
                                text = { Text(text = type.displayName()) },
                                onClick = {
                                    selectedType = type
                                    typeMenuExpanded = false
                                },
                            )
                        }
                    }
                }

                if (isCreditCard) {
                    OutlinedTextField(
                        value = creditLimitText,
                        onValueChange = { creditLimitText = it },
                        label = {
                            Text(text = stringResource(R.string.account_credit_limit_required_yuan))
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = creditLimitInvalid || creditLimitTooLow,
                        supportingText = if (creditLimitInvalid) {
                            { Text(text = stringResource(R.string.account_credit_limit_invalid)) }
                        } else if (creditLimitTooLow) {
                            {
                                Text(
                                    text = stringResource(
                                        R.string.account_credit_limit_below_initial,
                                        formatCents(initialBalanceCents ?: 0L),
                                    ),
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    DropdownField(
                        label = stringResource(R.string.account_billing_day_required_label),
                        selected = billingDay,
                        options = dayOptions,
                        optionLabel = { stringResource(R.string.common_day_of_month, it) },
                        onSelected = { billingDay = it },
                        enabled = !isSaving,
                    )

                    DropdownField(
                        label = stringResource(R.string.account_due_day_required_label),
                        selected = dueDay,
                        options = dayOptions,
                        optionLabel = { stringResource(R.string.common_day_of_month, it) },
                        onSelected = { dueDay = it },
                        enabled = !isSaving,
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cents = initialBalanceCents ?: return@TextButton
                    onConfirm(
                        name.trim(),
                        cents,
                        selectedType,
                        if (isCreditCard) creditLimitCents else null,
                        if (isCreditCard) billingDay else null,
                        if (isCreditCard) dueDay else null,
                    )
                },
                enabled = canSave,
            ) {
                Text(
                    text = if (isSaving) {
                        stringResource(R.string.common_saving)
                    } else {
                        stringResource(R.string.common_save)
                    },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(text = stringResource(R.string.common_cancel))
            }
        },
    )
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
            onConfirm = { _, _, _, _, _, _ -> },
        )
    }
}
