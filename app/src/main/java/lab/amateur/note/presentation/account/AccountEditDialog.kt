package lab.amateur.note.presentation.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import lab.amateur.note.R
import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.presentation.components.DropdownField
import lab.amateur.note.presentation.theme.NiceNoteTheme
import lab.amateur.note.presentation.util.displayName
import lab.amateur.note.presentation.util.formatCents
import lab.amateur.note.presentation.util.parseYuanToCents

private val accountEditDayOptions = (1..28).toList()

/**
 * 账户编辑：名称必填；信用卡额外编辑额度、账单日、还款日。
 * “启用账户”关闭后，记账表单下拉框会隐藏该账户，历史流水不受影响。
 */
@Composable
fun AccountEditDialog(
    account: Account,
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        creditLimitCents: Long?,
        billingDay: Int?,
        dueDay: Int?,
        enabled: Boolean,
    ) -> Unit,
) {
    var name by rememberSaveable(account.id) { mutableStateOf(account.name) }
    var enabled by rememberSaveable(account.id) { mutableStateOf(account.enabled) }
    var creditLimitText by rememberSaveable(account.id) {
        mutableStateOf(account.creditLimitCents?.let { formatCents(it) }.orEmpty())
    }
    var billingDay by rememberSaveable(account.id) { mutableStateOf(account.billingDay) }
    var dueDay by rememberSaveable(account.id) { mutableStateOf(account.dueDay) }

    val isCredit = account.type == AccountType.CREDIT
    val creditLimitCents = parseYuanToCents(creditLimitText)
    val creditLimitMissing = isCredit && (creditLimitText.isBlank() || creditLimitCents == null)
    val creditLimitBelowDebt = isCredit && creditLimitCents != null &&
        creditLimitCents < account.balanceCents
    val daysMissing = isCredit && (billingDay == null || dueDay == null)
    val canSave = name.isNotBlank() && !isSaving &&
        (!isCredit || (!creditLimitMissing && !creditLimitBelowDebt && !daysMissing))

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(text = stringResource(R.string.account_edit_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.account_type_locked,
                        account.type.displayName(),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(text = stringResource(R.string.account_name)) },
                    singleLine = true,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (isCredit) {
                    OutlinedTextField(
                        value = creditLimitText,
                        onValueChange = { creditLimitText = it },
                        label = { Text(text = stringResource(R.string.account_credit_limit_yuan)) },
                        singleLine = true,
                        enabled = !isSaving,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = creditLimitMissing || creditLimitBelowDebt,
                        supportingText = {
                            Text(
                                text = when {
                                    creditLimitMissing ->
                                        stringResource(R.string.account_credit_limit_invalid)

                                    creditLimitBelowDebt -> stringResource(
                                        R.string.account_credit_limit_below_debt,
                                        formatCents(account.balanceCents),
                                    )

                                    else -> stringResource(
                                        R.string.account_current_debt_value,
                                        formatCents(account.balanceCents),
                                    )
                                },
                                color = if (creditLimitMissing || creditLimitBelowDebt) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    DropdownField(
                        label = stringResource(R.string.account_billing_day_label),
                        selected = billingDay,
                        options = accountEditDayOptions,
                        optionLabel = { stringResource(R.string.common_day_of_month, it) },
                        onSelected = { billingDay = it },
                        enabled = !isSaving,
                    )

                    DropdownField(
                        label = stringResource(R.string.account_due_day_label),
                        selected = dueDay,
                        options = accountEditDayOptions,
                        optionLabel = { stringResource(R.string.common_day_of_month, it) },
                        onSelected = { dueDay = it },
                        enabled = !isSaving,
                    )

                    if (daysMissing) {
                        Text(
                            text = stringResource(R.string.account_days_missing),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.account_enabled),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = stringResource(R.string.account_enabled_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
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
                    onConfirm(
                        name.trim(),
                        if (isCredit) creditLimitCents else null,
                        if (isCredit) billingDay else null,
                        if (isCredit) dueDay else null,
                        enabled,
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

@Preview(showBackground = true)
@Composable
private fun AccountEditDialogPreview() {
    NiceNoteTheme {
        AccountEditDialog(
            account = Account(
                id = "1",
                type = AccountType.CREDIT,
                name = "银行信用卡",
                balanceCents = 1_280_00L,
                creditLimitCents = 5_000_00L,
                billingDay = 5,
                dueDay = 20,
                enabled = true,
                createdAt = 0L,
            ),
            isSaving = false,
            errorMessage = null,
            onDismiss = {},
            onConfirm = { _, _, _, _, _ -> },
        )
    }
}
