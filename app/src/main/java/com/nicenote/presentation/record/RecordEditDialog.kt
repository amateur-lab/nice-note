package com.nicenote.presentation.record

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nicenote.domain.model.Account
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.SubCategoryOption
import com.nicenote.domain.model.TradeSide
import com.nicenote.domain.model.expenseSubCategories
import com.nicenote.domain.model.incomeSubCategories
import com.nicenote.domain.util.TimeUtils
import com.nicenote.domain.util.calculateTradeAmountCents
import com.nicenote.presentation.components.DropdownField
import com.nicenote.presentation.util.formatCents
import com.nicenote.presentation.util.formatQuantityMilli
import com.nicenote.presentation.util.parseQuantityToMilli
import com.nicenote.presentation.util.parseYuanToCents
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

// 时间选择分两步：先选日期，再选时分；用 Int 常量便于 rememberSaveable。
private const val TIME_PICKER_NONE = 0
private const val TIME_PICKER_DATE = 1
private const val TIME_PICKER_TIME = 2

private enum class RecordType(val semanticType: SemanticType, val label: String) {
    EXPENSE(SemanticType.EXPENSE, "支出"),
    INCOME(SemanticType.INCOME, "收入"),
    CREDIT_CARD_REPAY(SemanticType.CREDIT_CARD_REPAY, "信用卡还款"),
    TRANSFER(SemanticType.TRANSFER, "转账"),
    INVEST_TRANSFER(SemanticType.INVEST_TRANSFER, "投资划转"),
    INVEST_TRADE(SemanticType.INVEST_TRADE, "投资交易"),
}

private fun subCategoriesFor(type: RecordType): List<SubCategoryOption> = when (type) {
    RecordType.EXPENSE -> expenseSubCategories
    RecordType.INCOME -> incomeSubCategories
    else -> emptyList()
}

private fun SemanticType.toRecordType(): RecordType = when (this) {
    SemanticType.INCOME -> RecordType.INCOME
    SemanticType.CREDIT_CARD_REPAY -> RecordType.CREDIT_CARD_REPAY
    SemanticType.TRANSFER -> RecordType.TRANSFER
    SemanticType.INVEST_TRANSFER -> RecordType.INVEST_TRANSFER
    SemanticType.INVEST_TRADE -> RecordType.INVEST_TRADE
    else -> RecordType.EXPENSE
}

/**
 * 新增 / 修改 / 删除记账记录的全屏 Dialog。
 * groupId 为 null 表示新增；非 null 表示编辑该交易组（预填并支持删除）。
 * 表单字段随语义类型动态切换：收支、信用卡还款、转账、投资划转、投资交易。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordEditDialog(
    groupId: String?,
    onDismiss: () -> Unit,
    viewModel: RecordEditViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isEditing = groupId != null
    val editingDetail = uiState.editingDetail?.takeIf { it.groupId == groupId }

    var recordType by rememberSaveable { mutableStateOf(RecordType.EXPENSE) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var selectedAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTargetAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedSubCategoryId by rememberSaveable {
        mutableStateOf(expenseSubCategories.first().id)
    }
    var note by rememberSaveable { mutableStateOf("") }
    var tradeSymbol by rememberSaveable { mutableStateOf("") }
    var tradeSideName by rememberSaveable { mutableStateOf(TradeSide.BUY.name) }
    var quantityText by rememberSaveable { mutableStateOf("") }
    var unitPriceText by rememberSaveable { mutableStateOf("") }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    // 新增时默认当前时间；编辑时由记录预填覆盖
    var occurredAtEpoch by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    var timePickerStep by rememberSaveable { mutableStateOf(TIME_PICKER_NONE) }
    var pendingDateEpochDay by rememberSaveable { mutableStateOf(0L) }

    LaunchedEffect(groupId) {
        viewModel.start(groupId)
    }

    LaunchedEffect(uiState.saveCompleted) {
        if (uiState.saveCompleted) {
            viewModel.consumeSaveCompleted()
            onDismiss()
        }
    }

    LaunchedEffect(uiState.deleteCompleted) {
        if (uiState.deleteCompleted) {
            viewModel.consumeDeleteCompleted()
            onDismiss()
        }
    }

    // 新增时的默认账户选择；账户仍在加载时不做处理
    LaunchedEffect(uiState.accounts, recordType) {
        if (uiState.isLoading) return@LaunchedEffect

        val accounts = uiState.accounts
        val nonCredit = accounts.filter { it.type != AccountType.CREDIT }
        val cashAccounts = accounts.filter {
            it.type == AccountType.BANK_DEBIT || it.type == AccountType.CASH
        }
        val creditCards = accounts.filter { it.type == AccountType.CREDIT }
        val investmentAccounts = accounts.filter { it.type == AccountType.INVESTMENT }

        val sourceOptions = when (recordType) {
            RecordType.CREDIT_CARD_REPAY,
            RecordType.INVEST_TRANSFER -> cashAccounts

            RecordType.TRANSFER -> nonCredit
            RecordType.INVEST_TRADE -> investmentAccounts
            RecordType.EXPENSE, RecordType.INCOME -> accounts
        }
        if (selectedAccountId == null || sourceOptions.none { it.id == selectedAccountId }) {
            selectedAccountId = sourceOptions.firstOrNull()?.id
        }

        val targetOptions = when (recordType) {
            RecordType.CREDIT_CARD_REPAY -> creditCards
            RecordType.TRANSFER -> nonCredit
            RecordType.INVEST_TRANSFER -> investmentAccounts
            RecordType.INVEST_TRADE -> emptyList<Account>()
            RecordType.EXPENSE, RecordType.INCOME -> emptyList<Account>()
        }
        if (targetOptions.isEmpty()) {
            if (recordType == RecordType.EXPENSE || recordType == RecordType.INCOME) {
                selectedTargetAccountId = null
            }
        } else if (selectedTargetAccountId == null ||
            targetOptions.none { it.id == selectedTargetAccountId } ||
            (recordType != RecordType.INVEST_TRADE &&
                selectedTargetAccountId == selectedAccountId)
        ) {
            selectedTargetAccountId = targetOptions
                .firstOrNull { it.id != selectedAccountId }
                ?.id
        }
    }

    // 编辑模式：记录加载完成后预填表单
    LaunchedEffect(groupId, editingDetail?.groupId) {
        val detail = editingDetail ?: return@LaunchedEffect
        if (detail.groupId != groupId) return@LaunchedEffect

        val type = detail.semanticType.toRecordType()
        recordType = type
        amountText = formatCents(detail.amountCents)
        occurredAtEpoch = detail.occurredAtEpoch
        selectedAccountId = detail.accountId
        selectedTargetAccountId = detail.targetAccountId
        selectedSubCategoryId = detail.subCategoryId
            ?: subCategoriesFor(type).firstOrNull()?.id
            ?: expenseSubCategories.first().id
        note = detail.note
        tradeSymbol = detail.tradeSymbol.orEmpty()
        tradeSideName = (detail.tradeSide ?: TradeSide.BUY).name
        quantityText = detail.quantityMilli?.let(::formatQuantityMilli).orEmpty()
        unitPriceText = detail.unitPriceCents?.let(::formatCents).orEmpty()
    }

    val dismissIfIdle: () -> Unit = {
        if (!uiState.isSaving) {
            viewModel.reset()
            onDismiss()
        }
    }

    val isRepay = recordType == RecordType.CREDIT_CARD_REPAY
    val isTransfer = recordType == RecordType.TRANSFER
    val isInvestTransfer = recordType == RecordType.INVEST_TRANSFER
    val isTrade = recordType == RecordType.INVEST_TRADE
    val isTransferLike = isTransfer || isInvestTransfer

    val accounts = uiState.accounts
    val nonCreditAccounts = accounts.filter { it.type != AccountType.CREDIT }
    val payerAccounts = accounts.filter {
        it.type == AccountType.BANK_DEBIT || it.type == AccountType.CASH
    }
    val creditCards = accounts.filter { it.type == AccountType.CREDIT }
    val investmentAccounts = accounts.filter { it.type == AccountType.INVESTMENT }

    val sourceAccounts = when (recordType) {
        RecordType.CREDIT_CARD_REPAY,
        RecordType.INVEST_TRANSFER -> payerAccounts

        RecordType.TRANSFER -> nonCreditAccounts
        RecordType.INVEST_TRADE -> investmentAccounts
        RecordType.EXPENSE, RecordType.INCOME -> accounts
    }
    val targetAccounts = when (recordType) {
        RecordType.CREDIT_CARD_REPAY -> creditCards
        RecordType.TRANSFER -> nonCreditAccounts.filter { it.id != selectedAccountId }
        RecordType.INVEST_TRANSFER -> investmentAccounts
        else -> emptyList<Account>()
    }

    // 用户把转出账户改成当前转入账户时，自动换一个转入账户，避免表单停在无效状态。
    LaunchedEffect(recordType, selectedAccountId, selectedTargetAccountId) {
        if (recordType == RecordType.TRANSFER &&
            selectedAccountId != null &&
            selectedTargetAccountId == selectedAccountId
        ) {
            selectedTargetAccountId = nonCreditAccounts
                .firstOrNull { it.id != selectedAccountId }
                ?.id
        }
    }

    val subCategories = subCategoriesFor(recordType)
    val selectedSubCategory = subCategories.firstOrNull { it.id == selectedSubCategoryId }
    val selectedAccount = accounts.firstOrNull { it.id == selectedAccountId }
    val selectedTargetAccount = accounts.firstOrNull { it.id == selectedTargetAccountId }
    val sourceIsPayer = selectedAccount?.type == AccountType.BANK_DEBIT ||
        selectedAccount?.type == AccountType.CASH
    val sourceIsNonCredit = selectedAccount != null &&
        selectedAccount.type != AccountType.CREDIT
    val targetIsCredit = selectedTargetAccount?.type == AccountType.CREDIT
    val targetIsInvestment = selectedTargetAccount?.type == AccountType.INVESTMENT
    val tradeSide = TradeSide.entries.firstOrNull { it.name == tradeSideName } ?: TradeSide.BUY

    val detailReady = !isEditing || editingDetail != null
    val formReady = detailReady && !uiState.isDetailLoading &&
        (!isEditing || !uiState.isLoading)

    val amountCents = parseYuanToCents(amountText)
    val amountInvalid = !isTrade && amountText.isNotBlank() &&
        (amountCents == null || amountCents <= 0)

    val quantityMilli = parseQuantityToMilli(quantityText)
    val unitPriceCents = parseYuanToCents(unitPriceText)
    val quantityInvalid = isTrade && quantityText.isNotBlank() &&
        (quantityMilli == null || quantityMilli <= 0)
    val priceInvalid = isTrade && unitPriceText.isNotBlank() &&
        (unitPriceCents == null || unitPriceCents <= 0)
    val tradeAmountCents = if (isTrade &&
        quantityMilli != null && quantityMilli > 0 &&
        unitPriceCents != null && unitPriceCents > 0
    ) {
        runCatching { calculateTradeAmountCents(quantityMilli, unitPriceCents) }.getOrNull()
    } else {
        null
    }
    val tradeAmountInvalid = isTrade && tradeAmountCents != null && tradeAmountCents <= 0
    val tradeAmountOverflow = isTrade &&
        quantityMilli != null && quantityMilli > 0 &&
        unitPriceCents != null && unitPriceCents > 0 &&
        tradeAmountCents == null

    // 编辑时当前余额已包含旧交易影响，界面限流会误判；交由事务回滚后校验。
    val enforceLimits = !isEditing
    val sourceBalanceInsufficient = enforceLimits && (isRepay || isTransferLike) &&
        amountCents != null && amountCents > 0 && selectedAccount != null &&
        amountCents > selectedAccount.balanceCents
    val cardDebtInsufficient = enforceLimits && isRepay &&
        amountCents != null && amountCents > 0 && selectedTargetAccount != null &&
        amountCents > selectedTargetAccount.balanceCents
    val buyCashInsufficient = enforceLimits && isTrade && tradeSide == TradeSide.BUY &&
        tradeAmountCents != null && selectedAccount != null &&
        tradeAmountCents > selectedAccount.balanceCents
    val sameAccount = isTransferLike && selectedAccountId != null &&
        selectedAccountId == selectedTargetAccountId

    val amountSupportText = when {
        amountInvalid -> "请输入大于 0 且最多两位小数的金额"
        sourceBalanceInsufficient -> if (isRepay) {
            "金额不能超过付款账户余额"
        } else {
            "金额不能超过转出账户余额"
        }

        cardDebtInsufficient -> "金额不能超过信用卡当前欠款"
        sameAccount -> "转出账户与转入账户不能相同"
        else -> null
    }
    val amountHasError = amountSupportText != null

    val tradeSupportText = when {
        quantityInvalid -> "请输入大于 0 且最多三位小数的数量"
        priceInvalid -> "请输入大于 0 且最多两位小数的单价"
        tradeAmountInvalid -> "成交金额必须大于 0"
        tradeAmountOverflow -> "成交金额超出可计算范围"
        buyCashInsufficient -> "买入金额不能超过投资账户现金余额"
        tradeAmountCents != null -> "成交金额：${formatCents(tradeAmountCents)} 元"
        else -> "成交金额 = 数量 × 单价，向下取整到分"
    }
    val tradeHasError = quantityInvalid || priceInvalid || tradeAmountInvalid ||
        tradeAmountOverflow || buyCashInsufficient

    val canSave = formReady && !uiState.isSaving && when (recordType) {
        RecordType.EXPENSE, RecordType.INCOME -> amountCents != null && amountCents > 0 &&
            selectedAccount != null && selectedSubCategory != null

        RecordType.CREDIT_CARD_REPAY ->
            amountCents != null && amountCents > 0 &&
                selectedAccount != null && selectedTargetAccount != null &&
                sourceIsPayer && targetIsCredit &&
                selectedTargetAccount.id != selectedAccount.id && !amountHasError

        RecordType.TRANSFER ->
            amountCents != null && amountCents > 0 &&
                selectedAccount != null && selectedTargetAccount != null &&
                sourceIsNonCredit && selectedTargetAccount.type != AccountType.CREDIT &&
                selectedTargetAccount.id != selectedAccount.id && !amountHasError

        RecordType.INVEST_TRANSFER ->
            amountCents != null && amountCents > 0 &&
                selectedAccount != null && selectedTargetAccount != null &&
                sourceIsPayer && targetIsInvestment &&
                selectedTargetAccount.id != selectedAccount.id && !amountHasError

        RecordType.INVEST_TRADE -> selectedAccount?.type == AccountType.INVESTMENT &&
            tradeSymbol.isNotBlank() &&
            quantityMilli != null && quantityMilli > 0 &&
            unitPriceCents != null && unitPriceCents > 0 &&
            tradeAmountCents != null && tradeAmountCents > 0 &&
            !tradeHasError
    }

    val errorMessage = uiState.errorMessage
    val detailErrorMessage = uiState.detailErrorMessage

    Dialog(
        onDismissRequest = dismissIfIdle,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Text(text = if (isEditing) "修改记录" else "记一笔")
                        },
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
                            if (isEditing) {
                                TextButton(
                                    onClick = { showDeleteConfirm = true },
                                    enabled = formReady && !uiState.isSaving,
                                ) {
                                    Text(
                                        text = "删除",
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    val accountId = selectedAccountId ?: return@TextButton
                                    when (recordType) {
                                        RecordType.INVEST_TRADE -> {
                                            val symbol = tradeSymbol.trim()
                                            val quantity = quantityMilli
                                            val price = unitPriceCents
                                            val tradeAmount = tradeAmountCents
                                            if (symbol.isNotEmpty() &&
                                                quantity != null && quantity > 0 &&
                                                price != null && price > 0 &&
                                                tradeAmount != null && tradeAmount > 0
                                            ) {
                                                viewModel.save(
                                                    RecordInput(
                                                        semanticType = SemanticType.INVEST_TRADE,
                                                        accountId = accountId,
                                                        amountCents = tradeAmount,
                                                        subCategoryId = null,
                                                        note = note,
                                                        occurredAtEpoch = occurredAtEpoch,
                                                        tradeSymbol = symbol,
                                                        tradeSide = tradeSide,
                                                        quantityMilli = quantity,
                                                        unitPriceCents = price,
                                                    ),
                                                )
                                            }
                                        }

                                        RecordType.CREDIT_CARD_REPAY,
                                        RecordType.TRANSFER,
                                        RecordType.INVEST_TRANSFER -> {
                                            val cents = amountCents
                                            val targetId = selectedTargetAccountId
                                            if (cents != null && cents > 0 && targetId != null) {
                                                viewModel.save(
                                                    RecordInput(
                                                        semanticType = recordType.semanticType,
                                                        accountId = accountId,
                                                        amountCents = cents,
                                                        subCategoryId = null,
                                                        note = note,
                                                        occurredAtEpoch = occurredAtEpoch,
                                                        targetAccountId = targetId,
                                                    ),
                                                )
                                            }
                                        }

                                        RecordType.EXPENSE, RecordType.INCOME -> {
                                            val cents = amountCents
                                            val subCategory = selectedSubCategory
                                            if (cents != null && cents > 0 &&
                                                subCategory != null
                                            ) {
                                                viewModel.save(
                                                    RecordInput(
                                                        semanticType = recordType.semanticType,
                                                        accountId = accountId,
                                                        amountCents = cents,
                                                        subCategoryId = subCategory.id,
                                                        note = note,
                                                        occurredAtEpoch = occurredAtEpoch,
                                                    ),
                                                )
                                            }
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
                when {
                    isEditing && !formReady && detailErrorMessage != null -> {
                        CenteredMessage(
                            text = detailErrorMessage,
                            isError = true,
                            modifier = Modifier.padding(innerPadding),
                        )
                    }

                    isEditing && !formReady -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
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

                            if (!isTrade) {
                                OutlinedTextField(
                                    value = amountText,
                                    onValueChange = { amountText = it },
                                    label = { Text(text = "金额（元）") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                    ),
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
                            }

                            OutlinedButton(
                                onClick = { timePickerStep = TIME_PICKER_DATE },
                                enabled = !uiState.isSaving,
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(
                                    horizontal = 16.dp,
                                    vertical = 12.dp,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.Start,
                                ) {
                                    Text(
                                        text = "时间",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = TimeUtils.formatDateTimeForDisplay(occurredAtEpoch),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                }
                            }

                            when (recordType) {
                                RecordType.CREDIT_CARD_REPAY -> {
                                    DropdownField(
                                        label = "付款账户",
                                        selected = payerAccounts.firstOrNull {
                                            it.id == selectedAccountId
                                        },
                                        options = payerAccounts,
                                        optionLabel = { it.name },
                                        onSelected = { selectedAccountId = it.id },
                                        enabled = payerAccounts.isNotEmpty() &&
                                            !uiState.isSaving,
                                    )

                                    DropdownField(
                                        label = "信用卡",
                                        selected = creditCards.firstOrNull {
                                            it.id == selectedTargetAccountId
                                        },
                                        options = creditCards,
                                        optionLabel = { it.name },
                                        onSelected = { selectedTargetAccountId = it.id },
                                        enabled = creditCards.isNotEmpty() &&
                                            !uiState.isSaving,
                                    )

                                    if (!uiState.isLoading &&
                                        (payerAccounts.isEmpty() || creditCards.isEmpty())
                                    ) {
                                        FieldError("需要至少一个借记卡/现金账户和一张信用卡")
                                    }
                                }

                                RecordType.TRANSFER, RecordType.INVEST_TRANSFER -> {
                                    DropdownField(
                                        label = "转出账户",
                                        selected = sourceAccounts.firstOrNull {
                                            it.id == selectedAccountId
                                        },
                                        options = sourceAccounts,
                                        optionLabel = { it.name },
                                        onSelected = { selectedAccountId = it.id },
                                        enabled = sourceAccounts.isNotEmpty() &&
                                            !uiState.isSaving,
                                    )

                                    DropdownField(
                                        label = if (isInvestTransfer) "投资账户" else "转入账户",
                                        selected = targetAccounts.firstOrNull {
                                            it.id == selectedTargetAccountId
                                        },
                                        options = targetAccounts,
                                        optionLabel = { it.name },
                                        onSelected = { selectedTargetAccountId = it.id },
                                        enabled = targetAccounts.isNotEmpty() &&
                                            !uiState.isSaving,
                                    )

                                    if (!uiState.isLoading) {
                                        when {
                                            isTransfer && nonCreditAccounts.size < 2 ->
                                                FieldError("需要至少两个非信用卡账户")

                                            isInvestTransfer && payerAccounts.isEmpty() ->
                                                FieldError("需要至少一个借记卡/现金账户")

                                            isInvestTransfer && investmentAccounts.isEmpty() ->
                                                FieldError("需要至少一个投资账户")
                                        }
                                    }
                                }

                                RecordType.INVEST_TRADE -> {
                                    DropdownField(
                                        label = "投资账户",
                                        selected = investmentAccounts.firstOrNull {
                                            it.id == selectedAccountId
                                        },
                                        options = investmentAccounts,
                                        optionLabel = { it.name },
                                        onSelected = { selectedAccountId = it.id },
                                        enabled = investmentAccounts.isNotEmpty() &&
                                            !uiState.isSaving,
                                    )

                                    OutlinedTextField(
                                        value = tradeSymbol,
                                        onValueChange = { tradeSymbol = it },
                                        label = { Text(text = "标的名称/代码") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = tradeSide == TradeSide.BUY,
                                            onClick = { tradeSideName = TradeSide.BUY.name },
                                            label = { Text(text = "买入") },
                                            enabled = !uiState.isSaving,
                                        )
                                        FilterChip(
                                            selected = tradeSide == TradeSide.SELL,
                                            onClick = { tradeSideName = TradeSide.SELL.name },
                                            label = { Text(text = "卖出") },
                                            enabled = !uiState.isSaving,
                                        )
                                    }

                                    OutlinedTextField(
                                        value = quantityText,
                                        onValueChange = { quantityText = it },
                                        label = { Text(text = "数量（股）") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Decimal,
                                        ),
                                        isError = quantityInvalid,
                                        supportingText = {
                                            Text(
                                                text = if (quantityInvalid) {
                                                    "请输入大于 0 且最多三位小数的数量"
                                                } else {
                                                    "支持小数，例如 0.5 股"
                                                },
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )

                                    OutlinedTextField(
                                        value = unitPriceText,
                                        onValueChange = { unitPriceText = it },
                                        label = { Text(text = "单价（元）") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Decimal,
                                        ),
                                        isError = priceInvalid,
                                        supportingText = {
                                            Text(
                                                text = if (priceInvalid) {
                                                    "请输入大于 0 且最多两位小数的单价"
                                                } else {
                                                    "每股价格"
                                                },
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )

                                    Text(
                                        text = tradeSupportText,
                                        color = if (tradeHasError) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                    )

                                    if (!uiState.isLoading && investmentAccounts.isEmpty()) {
                                        FieldError("需要至少一个投资账户")
                                    }
                                }

                                RecordType.EXPENSE, RecordType.INCOME -> {
                                    DropdownField(
                                        label = "账户",
                                        selected = selectedAccount,
                                        options = accounts,
                                        optionLabel = { it.name },
                                        onSelected = { selectedAccountId = it.id },
                                        enabled = accounts.isNotEmpty() && !uiState.isSaving,
                                    )

                                    DropdownField(
                                        label = "类别",
                                        selected = selectedSubCategory,
                                        options = subCategories,
                                        optionLabel = { it.label },
                                        onSelected = { selectedSubCategoryId = it.id },
                                        enabled = !uiState.isSaving,
                                    )

                                    if (!uiState.isLoading && accounts.isEmpty()) {
                                        FieldError("暂无可选账户，请先添加账户")
                                    }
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
    }

    when (timePickerStep) {
        TIME_PICKER_DATE -> RecordDatePickerDialog(
            initialEpochMillis = occurredAtEpoch,
            onDismiss = { timePickerStep = TIME_PICKER_NONE },
            onConfirm = { date ->
                pendingDateEpochDay = date.toEpochDay()
                timePickerStep = TIME_PICKER_TIME
            },
        )

        TIME_PICKER_TIME -> RecordTimePickerDialog(
            initialEpochMillis = occurredAtEpoch,
            onDismiss = { timePickerStep = TIME_PICKER_NONE },
            onConfirm = { hour, minute ->
                // 保留原有的秒/毫秒，降低补账到同一分钟时交易组 id 冲突的概率
                val previous = Instant.ofEpochMilli(occurredAtEpoch)
                    .atZone(ZoneId.systemDefault())
                occurredAtEpoch = TimeUtils.toEpochMillis(
                    date = LocalDate.ofEpochDay(pendingDateEpochDay),
                    hour = hour,
                    minute = minute,
                    second = previous.second,
                    millisecond = previous.nano / 1_000_000,
                )
                timePickerStep = TIME_PICKER_NONE
            },
        )

        else -> Unit
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(text = "删除记录") },
            text = {
                Text(text = "删除后将回滚该笔交易对账户余额/投资持仓的影响，且不可恢复。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.delete()
                    },
                    enabled = !uiState.isSaving,
                ) {
                    Text(
                        text = "删除",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(text = "取消")
                }
            },
        )
    }
}

@Composable
private fun FieldError(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordDatePickerDialog(
    initialEpochMillis: Long,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val initialDate = Instant.ofEpochMilli(initialEpochMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialDate.toUtcStartOfDayMillis(),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordTimePickerDialog(
    initialEpochMillis: Long,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
) {
    val initialTime = Instant.ofEpochMilli(initialEpochMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
    val timePickerState = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = true,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "选择时间") },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TimePicker(state = timePickerState)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(timePickerState.hour, timePickerState.minute) },
            ) {
                Text(text = "确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消")
            }
        },
    )
}

// Material3 DatePicker 以 UTC 零点毫秒表示日期，与本地区间的转换在此显式处理。
private fun LocalDate.toUtcStartOfDayMillis(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
private fun CenteredMessage(
    text: String,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (isError) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
