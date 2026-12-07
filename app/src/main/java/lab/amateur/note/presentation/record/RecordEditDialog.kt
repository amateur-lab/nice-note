package lab.amateur.note.presentation.record

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import lab.amateur.note.R
import lab.amateur.note.domain.model.Account
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.model.DebtItem
import lab.amateur.note.domain.model.RecentExpense
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.SubCategory
import lab.amateur.note.domain.model.SubCategoryType
import lab.amateur.note.domain.model.TradeSide
import lab.amateur.note.domain.util.TimeUtils
import lab.amateur.note.presentation.components.DropdownField
import lab.amateur.note.presentation.util.formatCents
import lab.amateur.note.presentation.util.parseYuanToCents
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
    TRANSFER(SemanticType.TRANSFER, "转账"),
    DEBT_LEND(SemanticType.DEBT_LEND, "借出"),
    DEBT_BORROW(SemanticType.DEBT_BORROW, "借入"),
    DEBT_RECEIVE(SemanticType.DEBT_RECEIVE, "收款"),
    DEBT_REPAY(SemanticType.DEBT_REPAY, "还款"),
    CREDIT_CARD_REPAY(SemanticType.CREDIT_CARD_REPAY, "信用卡还款"),
    REFUND(SemanticType.REFUND, "退款/报销"),
    INVEST_TRADE(SemanticType.INVEST_TRADE, "投资交易"),
    ADJUSTMENT(SemanticType.ADJUSTMENT, "余额调整"),
}

private val RecordType.isDebtIssue: Boolean
    get() = this == RecordType.DEBT_LEND || this == RecordType.DEBT_BORROW

private val RecordType.isDebtSettlement: Boolean
    get() = this == RecordType.DEBT_RECEIVE || this == RecordType.DEBT_REPAY

private fun RecordType.subCategoryType(): SubCategoryType? = when (this) {
    RecordType.EXPENSE -> SubCategoryType.EXPENSE
    RecordType.INCOME -> SubCategoryType.INCOME
    else -> null
}

private fun subCategoriesFor(
    type: RecordType,
    all: List<SubCategory>,
): List<SubCategory> {
    val subCategoryType = type.subCategoryType() ?: return emptyList()
    return all.filter { it.enabled && it.type == subCategoryType }
}

private fun SemanticType.toRecordType(): RecordType = when (this) {
    SemanticType.INCOME -> RecordType.INCOME
    SemanticType.CREDIT_CARD_REPAY -> RecordType.CREDIT_CARD_REPAY
    SemanticType.TRANSFER -> RecordType.TRANSFER
    // 历史“投资划转”记录按转账展示和修改，保存后迁移为 TRANSFER。
    SemanticType.INVEST_TRANSFER -> RecordType.TRANSFER
    SemanticType.INVEST_TRADE -> RecordType.INVEST_TRADE
    SemanticType.DEBT_LEND -> RecordType.DEBT_LEND
    SemanticType.DEBT_BORROW -> RecordType.DEBT_BORROW
    SemanticType.DEBT_RECEIVE -> RecordType.DEBT_RECEIVE
    SemanticType.DEBT_REPAY -> RecordType.DEBT_REPAY
    SemanticType.REFUND -> RecordType.REFUND
    SemanticType.ADJUSTMENT -> RecordType.ADJUSTMENT
    else -> RecordType.EXPENSE
}

/**
 * 退款/报销“关联原支出”下拉项。groupId 为 null 表示不关联。
 */
private data class ExpenseLinkOption(
    val groupId: String?,
    val label: String,
)

/**
 * 细项（项目）下拉项。id 为 null 表示“不指定”。
 */
private data class ProjectOption(
    val id: String?,
    val label: String,
)

private fun RecentExpense.linkLabel(): String {
    val date = TimeUtils.formatDateForDisplay(occurredAtEpoch)
    val account = accountNames.firstOrNull()?.let { " · $it" }.orEmpty()
    val noteText = note.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
    return "$date · ${formatCents(amountCents)}$account$noteText"
}

@Composable
private fun DebtItem.dropdownLabel(): String {
    val due = dueDateEpoch?.let { " · ${TimeUtils.formatDateForDisplay(it)}" }.orEmpty()
    if (remainingCents == 0L) {
        return stringResource(
            R.string.record_debt_dropdown_settled,
            counterpartyName,
            due,
        )
    }
    val kind = stringResource(
        if (direction == DebtDirection.LEND) {
            R.string.debt_receivable_short
        } else {
            R.string.debt_payable_short
        },
    )
    return stringResource(
        R.string.record_debt_dropdown_open,
        counterpartyName,
        kind,
        formatCents(remainingCents),
        due,
    )
}

/**
 * 新增 / 修改 / 删除记账记录的全屏 Dialog。
 * groupId 为 null 表示新增；非 null 表示编辑该交易组（预填并支持删除）。
 * 表单字段随语义类型动态切换：收支、信用卡还款、转账、投资交易、退款/报销、余额调整。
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
        mutableStateOf<String?>(null)
    }
    var selectedProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var tradeSideName by rememberSaveable { mutableStateOf(TradeSide.BUY.name) }
    var counterpartyName by rememberSaveable { mutableStateOf("") }
    var dueDateEpoch by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedDebtIssueGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedExpenseGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var targetBalanceText by rememberSaveable { mutableStateOf("") }
    var showDueDatePicker by rememberSaveable { mutableStateOf(false) }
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
        val nonInvestment = accounts.filter { it.type != AccountType.INVESTMENT }
        val cashAccounts = accounts.filter {
            it.type == AccountType.BANK_DEBIT || it.type == AccountType.CASH
        }
        val creditCards = accounts.filter { it.type == AccountType.CREDIT }
        val investmentAccounts = accounts.filter { it.type == AccountType.INVESTMENT }

        val sourceOptions = when (recordType) {
            RecordType.CREDIT_CARD_REPAY,
            RecordType.DEBT_LEND,
            RecordType.DEBT_BORROW,
            RecordType.DEBT_RECEIVE,
            RecordType.DEBT_REPAY -> cashAccounts

            // 转账两端都允许借记卡、现金和投资账户，仅排除信用卡。
            RecordType.TRANSFER -> nonCredit
            RecordType.INVEST_TRADE -> investmentAccounts
            // 退款可能原路退回信用卡，入账账户包含借记卡/现金/信用卡。
            RecordType.REFUND -> nonInvestment
            RecordType.ADJUSTMENT -> accounts
            RecordType.EXPENSE, RecordType.INCOME -> nonInvestment
        }
        if (selectedAccountId == null || sourceOptions.none { it.id == selectedAccountId }) {
            selectedAccountId = sourceOptions.firstOrNull()?.id
        }

        val targetOptions = when (recordType) {
            RecordType.CREDIT_CARD_REPAY -> creditCards
            RecordType.TRANSFER -> nonCredit
            RecordType.INVEST_TRADE,
            RecordType.EXPENSE,
            RecordType.INCOME,
            RecordType.DEBT_LEND,
            RecordType.DEBT_BORROW,
            RecordType.DEBT_RECEIVE,
            RecordType.DEBT_REPAY,
            RecordType.REFUND,
            RecordType.ADJUSTMENT -> emptyList<Account>()
        }
        if (targetOptions.isEmpty()) {
            selectedTargetAccountId = null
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

    // 新增时分类从数据库异步加载：选中当前收入/支出类型下第一个启用分类。
    // 编辑时保留原分类；若原分类已停用，下拉框为空并提示重新选择。
    LaunchedEffect(recordType, uiState.areSubCategoriesLoaded, uiState.subCategories) {
        if (!isEditing && uiState.areSubCategoriesLoaded) {
            val options = subCategoriesFor(recordType, uiState.subCategories)
            if (options.none { it.id == selectedSubCategoryId }) {
                selectedSubCategoryId = options.firstOrNull()?.id
                selectedProjectId = null
            }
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
        selectedProjectId = detail.projectId
        note = detail.note
        tradeSideName = (detail.tradeSide ?: TradeSide.BUY).name
        counterpartyName = detail.counterpartyName.orEmpty()
        dueDateEpoch = detail.dueDateEpoch
        selectedDebtIssueGroupId = if (type.isDebtSettlement) {
            detail.linkedGroupId
        } else {
            null
        }
        selectedExpenseGroupId = if (type == RecordType.REFUND) {
            detail.linkedGroupId
        } else {
            null
        }
        targetBalanceText = detail.targetBalanceCents?.let { formatCents(it) }.orEmpty()
    }

    val dismissIfIdle: () -> Unit = {
        if (!uiState.isSaving) {
            viewModel.reset()
            onDismiss()
        }
    }

    val isRepay = recordType == RecordType.CREDIT_CARD_REPAY
    val isTransfer = recordType == RecordType.TRANSFER
    val isTrade = recordType == RecordType.INVEST_TRADE
    val isDebtIssueType = recordType.isDebtIssue
    val isDebtSettlementType = recordType.isDebtSettlement
    val isDebtOut = recordType == RecordType.DEBT_LEND ||
        recordType == RecordType.DEBT_REPAY

    val accounts = uiState.accounts
    val nonCreditAccounts = accounts.filter { it.type != AccountType.CREDIT }
    val nonInvestmentAccounts = accounts.filter { it.type != AccountType.INVESTMENT }
    val payerAccounts = accounts.filter {
        it.type == AccountType.BANK_DEBIT || it.type == AccountType.CASH
    }
    // 借贷只允许借记卡/现金；信用卡严禁参与（用户确认规则）。
    val debtAccounts = payerAccounts
    val creditCards = accounts.filter { it.type == AccountType.CREDIT }
    val investmentAccounts = accounts.filter { it.type == AccountType.INVESTMENT }

    val sourceAccounts = when (recordType) {
        RecordType.CREDIT_CARD_REPAY -> payerAccounts

        RecordType.DEBT_LEND,
        RecordType.DEBT_BORROW,
        RecordType.DEBT_RECEIVE,
        RecordType.DEBT_REPAY -> debtAccounts

        RecordType.TRANSFER -> nonCreditAccounts
        RecordType.INVEST_TRADE -> investmentAccounts
        RecordType.REFUND -> nonInvestmentAccounts
        RecordType.ADJUSTMENT -> accounts
        RecordType.EXPENSE, RecordType.INCOME -> nonInvestmentAccounts
    }
    val targetAccounts = when (recordType) {
        RecordType.CREDIT_CARD_REPAY -> creditCards
        // 转入账户可以是任何非信用卡账户，包括投资账户。
        RecordType.TRANSFER -> nonCreditAccounts.filter { it.id != selectedAccountId }
        else -> emptyList<Account>()
    }

    val debtDirection = when (recordType) {
        RecordType.DEBT_RECEIVE -> DebtDirection.LEND
        RecordType.DEBT_REPAY -> DebtDirection.BORROW
        else -> null
    }
    val editingLinkedDebt = editingDetail?.linkedDebt
    // 编辑收款/还款时，当前债务的 settledCents 已包含本笔旧冲减；
    // 展示“修改后可用余额”时先把它加回来，避免下拉显示误导性的剩余金额。
    val currentDebtForDisplay = if (isEditing && isDebtSettlementType &&
        editingLinkedDebt != null
    ) {
        val returnedAmount = editingDetail?.amountCents ?: 0L
        editingLinkedDebt.copy(
            settledCents = (editingLinkedDebt.settledCents - returnedAmount)
                .coerceAtLeast(0L),
        )
    } else {
        editingLinkedDebt
    }
    val debtOptions = if (debtDirection == null) {
        emptyList()
    } else {
        val openDebts = uiState.openDebts.filter { it.direction == debtDirection }
        val currentDebt = currentDebtForDisplay?.takeIf { it.direction == debtDirection }
        if (isEditing && currentDebt != null) {
            if (openDebts.any { it.issueGroupId == currentDebt.issueGroupId }) {
                openDebts.map {
                    if (it.issueGroupId == currentDebt.issueGroupId) currentDebt else it
                }
            } else {
                // 编辑已结清记录的最后一笔冲减时，关联债务不在 OPEN 列表，需补回。
                openDebts + currentDebt
            }
        } else {
            openDebts
        }
    }
    val selectedDebt = debtOptions.firstOrNull {
        it.issueGroupId == selectedDebtIssueGroupId
    }
    // 关联原支出下拉：首项“不关联”。编辑较早的退款时，已关联记录可能
    // 不在最近 20 条内，补一个占位项避免保存时丢失关联。
    val noLinkLabel = stringResource(R.string.record_no_link)
    val earlierExpenseLabel = stringResource(R.string.record_earlier_expense)
    val expenseOptions = buildList {
        add(ExpenseLinkOption(null, noLinkLabel))
        uiState.recentExpenses.forEach { expense ->
            add(ExpenseLinkOption(expense.groupId, expense.linkLabel()))
        }
        val linkedId = editingDetail
            ?.takeIf { it.semanticType == SemanticType.REFUND }
            ?.linkedGroupId
        if (recordType == RecordType.REFUND && linkedId != null &&
            none { it.groupId == linkedId }
        ) {
            add(ExpenseLinkOption(linkedId, earlierExpenseLabel))
        }
    }
    // 已有后续收款/还款的借出/借入：金额与类型锁定，只允许改往来对象/到期日/备注。
    val issueAmountLocked = isEditing && isDebtIssueType &&
        (editingDetail?.linkedDebt?.settledCents ?: 0L) > 0L
    val deleteBlockedBySettlement = issueAmountLocked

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

    val subCategories = subCategoriesFor(recordType, uiState.subCategories)
    val selectedSubCategory = subCategories.firstOrNull { it.id == selectedSubCategoryId }
    val categoryProjects = uiState.projects.filter {
        it.subCategoryId == selectedSubCategoryId
    }
    val enabledCategoryProjects = categoryProjects.filter { it.enabled }
    // 编辑旧记录时保留已停用的当前细项，避免保存时静默清空。
    val currentEditingProject = if (
        isEditing && editingDetail?.subCategoryId == selectedSubCategoryId
    ) {
        categoryProjects.firstOrNull { it.id == editingDetail?.projectId }
    } else {
        null
    }
    val noProjectLabel = stringResource(R.string.record_project_none)
    val disabledProject = currentEditingProject?.takeIf { project ->
        !project.enabled && enabledCategoryProjects.none { it.id == project.id }
    }
    val disabledProjectLabel = if (disabledProject != null) {
        stringResource(R.string.record_project_disabled, disabledProject.name)
    } else {
        null
    }
    val projectOptions = buildList {
        add(ProjectOption(id = null, label = noProjectLabel))
        enabledCategoryProjects.forEach { project ->
            add(ProjectOption(id = project.id, label = project.name))
        }
        if (disabledProject != null && disabledProjectLabel != null) {
            add(
                ProjectOption(
                    id = disabledProject.id,
                    label = disabledProjectLabel,
                ),
            )
        }
    }
    val selectedProject = projectOptions.firstOrNull { it.id == selectedProjectId }
        ?: projectOptions.first()
    val editingSubCategoryDisabled = isEditing &&
        uiState.areSubCategoriesLoaded &&
        recordType.subCategoryType() != null &&
        editingDetail?.subCategoryId != null &&
        subCategories.none { it.id == editingDetail.subCategoryId }
    // 收入/支出只允许非投资账户；若旧记录指向投资账户，需重新选择后才能保存。
    val selectedAccount = if (
        recordType == RecordType.EXPENSE || recordType == RecordType.INCOME
    ) {
        nonInvestmentAccounts.firstOrNull { it.id == selectedAccountId }
    } else {
        accounts.firstOrNull { it.id == selectedAccountId }
    }
    val selectedTargetAccount = accounts.firstOrNull { it.id == selectedTargetAccountId }
    val sourceIsPayer = selectedAccount?.type == AccountType.BANK_DEBIT ||
        selectedAccount?.type == AccountType.CASH
    val sourceIsNonCredit = selectedAccount != null &&
        selectedAccount.type != AccountType.CREDIT
    val targetIsCredit = selectedTargetAccount?.type == AccountType.CREDIT
    val tradeSide = TradeSide.entries.firstOrNull { it.name == tradeSideName } ?: TradeSide.BUY

    val detailReady = !isEditing || editingDetail != null
    val formReady = detailReady && !uiState.isDetailLoading &&
        (!isEditing || !uiState.isLoading)

    val amountCents = parseYuanToCents(amountText)
    val amountInvalid = amountText.isNotBlank() &&
        (amountCents == null || amountCents <= 0)

    // 编辑时当前余额已包含旧交易影响，界面限流会误判；交由事务回滚后校验。
    val enforceLimits = !isEditing
    val sourceBalanceInsufficient = enforceLimits &&
        (isRepay || isTransfer || isDebtOut) &&
        amountCents != null && amountCents > 0 && selectedAccount != null &&
        amountCents > selectedAccount.balanceCents
    val cardDebtInsufficient = enforceLimits && isRepay &&
        amountCents != null && amountCents > 0 && selectedTargetAccount != null &&
        amountCents > selectedTargetAccount.balanceCents
    val buyCashInsufficient = enforceLimits && isTrade && tradeSide == TradeSide.BUY &&
        amountCents != null && amountCents > 0 && selectedAccount != null &&
        amountCents > selectedAccount.balanceCents
    // 退款原路退回信用卡时，入账的 DEBIT 不能超过当前欠款，否则欠款会变成负数。
    val refundCreditInsufficient = enforceLimits &&
        recordType == RecordType.REFUND &&
        selectedAccount != null &&
        selectedAccount.type == AccountType.CREDIT &&
        amountCents != null && amountCents > 0 &&
        amountCents > selectedAccount.balanceCents
    // 债务下拉中的当前债务已按“先回滚本笔旧冲减”调整，因此编辑时也可直接校验剩余额度。
    val debtRemainingInsufficient = isDebtSettlementType &&
        selectedDebt != null && amountCents != null && amountCents > 0 &&
        amountCents > selectedDebt.remainingCents
    val sameAccount = isTransfer && selectedAccountId != null &&
        selectedAccountId == selectedTargetAccountId

    val amountSupportText = when {
        issueAmountLocked -> stringResource(R.string.record_amount_locked)
        amountInvalid -> stringResource(R.string.record_amount_invalid)
        sourceBalanceInsufficient -> stringResource(
            when {
                isDebtOut -> R.string.record_amount_exceeds_source
                isRepay -> R.string.record_amount_exceeds_payer
                else -> R.string.record_amount_exceeds_transfer_out
            },
        )

        cardDebtInsufficient -> stringResource(R.string.record_amount_exceeds_credit_debt)
        buyCashInsufficient -> stringResource(R.string.record_amount_exceeds_investment_cash)
        refundCreditInsufficient -> stringResource(R.string.record_refund_exceeds_credit_debt)
        debtRemainingInsufficient -> stringResource(R.string.record_amount_exceeds_debt)
        sameAccount -> stringResource(R.string.record_same_account)
        else -> null
    }
    val amountHasError = !issueAmountLocked && amountSupportText != null

    // 余额调整：目标余额必须是合法非负数；新建时与当前余额相同、信用卡超额度都在此拦截。
    val targetBalanceCents = parseYuanToCents(targetBalanceText)
    val adjustmentTargetError = when {
        targetBalanceText.isNotBlank() && targetBalanceCents == null ->
            stringResource(R.string.record_target_balance_invalid)

        targetBalanceCents != null && !isEditing && selectedAccount != null &&
            targetBalanceCents == selectedAccount.balanceCents ->
            stringResource(R.string.record_target_balance_unchanged)

        targetBalanceCents != null && selectedAccount != null &&
            selectedAccount.type == AccountType.CREDIT &&
            selectedAccount.creditLimitCents != null &&
            targetBalanceCents > selectedAccount.creditLimitCents ->
            stringResource(R.string.record_adjustment_exceeds_limit)

        else -> null
    }
    // 编辑历史余额调整时，目标余额是“当时”的余额；后续交易会另行叠加到当前余额。
    val historicalTargetCents = editingDetail?.targetBalanceCents
        ?.takeIf { isEditing && recordType == RecordType.ADJUSTMENT }
    val historicalAdjustmentTargetText = if (historicalTargetCents != null) {
        stringResource(
            R.string.record_original_target_balance,
            formatCents(historicalTargetCents),
        ) + " · "
    } else {
        ""
    }
    val adjustmentSupportText = when {
        selectedAccount == null -> stringResource(R.string.record_select_target_balance)
        selectedAccount.type == AccountType.CREDIT ->
            historicalAdjustmentTargetText +
                stringResource(
                    R.string.record_current_debt_and_limit,
                    formatCents(selectedAccount.balanceCents),
                    formatCents(selectedAccount.creditLimitCents ?: 0L),
                )

        else -> historicalAdjustmentTargetText +
            stringResource(
                R.string.record_current_balance,
                formatCents(selectedAccount.balanceCents),
            )
    }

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

        RecordType.INVEST_TRADE -> selectedAccount?.type == AccountType.INVESTMENT &&
            amountCents != null && amountCents > 0 && !amountHasError

        RecordType.DEBT_LEND, RecordType.DEBT_BORROW ->
            amountCents != null && amountCents > 0 &&
                selectedAccount != null && sourceIsPayer &&
                counterpartyName.isNotBlank() && dueDateEpoch != null &&
                !amountHasError

        RecordType.DEBT_RECEIVE, RecordType.DEBT_REPAY ->
            amountCents != null && amountCents > 0 &&
                selectedAccount != null && sourceIsPayer &&
                selectedDebt != null && !amountHasError

        RecordType.REFUND ->
            amountCents != null && amountCents > 0 &&
                selectedAccount != null &&
                selectedAccount.type != AccountType.INVESTMENT &&
                !amountHasError

        RecordType.ADJUSTMENT ->
            selectedAccount != null && targetBalanceCents != null &&
                adjustmentTargetError == null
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
                            Text(
                                text = if (isEditing) {
                                    stringResource(R.string.record_edit_title)
                                } else {
                                    stringResource(R.string.record_add)
                                },
                            )
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = dismissIfIdle,
                                enabled = !uiState.isSaving,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.common_close),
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
                                        text = stringResource(R.string.common_delete),
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    val accountId = selectedAccountId ?: return@TextButton
                                    when (recordType) {
                                        RecordType.INVEST_TRADE -> {
                                            val cents = amountCents
                                            if (cents != null && cents > 0) {
                                                viewModel.save(
                                                    RecordInput(
                                                        semanticType = SemanticType.INVEST_TRADE,
                                                        accountId = accountId,
                                                        amountCents = cents,
                                                        subCategoryId = null,
                                                        note = note,
                                                        occurredAtEpoch = occurredAtEpoch,
                                                        tradeSide = tradeSide,
                                                    ),
                                                )
                                            }
                                        }

                                        RecordType.DEBT_LEND,
                                        RecordType.DEBT_BORROW -> {
                                            val cents = amountCents
                                            val dueDate = dueDateEpoch
                                            if (cents != null && cents > 0 &&
                                                counterpartyName.isNotBlank() &&
                                                dueDate != null
                                            ) {
                                                viewModel.save(
                                                    RecordInput(
                                                        semanticType = recordType.semanticType,
                                                        accountId = accountId,
                                                        amountCents = cents,
                                                        subCategoryId = null,
                                                        note = note,
                                                        occurredAtEpoch = occurredAtEpoch,
                                                        counterpartyName =
                                                            counterpartyName.trim(),
                                                        dueDateEpoch = dueDate,
                                                    ),
                                                )
                                            }
                                        }

                                        RecordType.DEBT_RECEIVE,
                                        RecordType.DEBT_REPAY -> {
                                            val cents = amountCents
                                            val debtIssueGroupId =
                                                selectedDebtIssueGroupId
                                            if (cents != null && cents > 0 &&
                                                debtIssueGroupId != null
                                            ) {
                                                viewModel.save(
                                                    RecordInput(
                                                        semanticType = recordType.semanticType,
                                                        accountId = accountId,
                                                        amountCents = cents,
                                                        subCategoryId = null,
                                                        note = note,
                                                        occurredAtEpoch = occurredAtEpoch,
                                                        debtIssueGroupId =
                                                            debtIssueGroupId,
                                                    ),
                                                )
                                            }
                                        }

                                        RecordType.CREDIT_CARD_REPAY,
                                        RecordType.TRANSFER -> {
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

                                        RecordType.REFUND -> {
                                            val cents = amountCents
                                            if (cents != null && cents > 0) {
                                                viewModel.save(
                                                    RecordInput(
                                                        semanticType = SemanticType.REFUND,
                                                        accountId = accountId,
                                                        amountCents = cents,
                                                        subCategoryId = null,
                                                        note = note,
                                                        occurredAtEpoch = occurredAtEpoch,
                                                        linkedExpenseGroupId =
                                                            selectedExpenseGroupId,
                                                    ),
                                                )
                                            }
                                        }

                                        RecordType.ADJUSTMENT -> {
                                            val target = targetBalanceCents
                                            if (target != null) {
                                                viewModel.save(
                                                    RecordInput(
                                                        semanticType = SemanticType.ADJUSTMENT,
                                                        accountId = accountId,
                                                        amountCents = 0L,
                                                        subCategoryId = null,
                                                        note = note,
                                                        occurredAtEpoch = occurredAtEpoch,
                                                        targetBalanceCents = target,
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
                                                        projectId = selectedProject.id,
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
                                Text(
                                    text = if (uiState.isSaving) {
                                        stringResource(R.string.common_saving)
                                    } else {
                                        stringResource(R.string.common_save)
                                    },
                                )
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
                                            if (!type.isDebtIssue) {
                                                counterpartyName = ""
                                                dueDateEpoch = null
                                            }
                                            if (!type.isDebtSettlement) {
                                                selectedDebtIssueGroupId = null
                                            }
                                            if (type != RecordType.REFUND) {
                                                selectedExpenseGroupId = null
                                            }
                                            selectedSubCategoryId = subCategoriesFor(
                                                type,
                                                uiState.subCategories,
                                            ).firstOrNull()?.id
                                            selectedProjectId = null
                                        },
                                        label = { Text(text = type.label) },
                                        enabled = !uiState.isSaving &&
                                            (!issueAmountLocked || recordType == type),
                                    )
                                }
                            }

                            if (recordType == RecordType.ADJUSTMENT) {
                                OutlinedTextField(
                                    value = targetBalanceText,
                                    onValueChange = { targetBalanceText = it },
                                    label = {
                                        Text(
                                            text = stringResource(
                                                R.string.record_target_balance_label,
                                            ),
                                        )
                                    },
                                    singleLine = true,
                                    enabled = !uiState.isSaving,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                    ),
                                    isError = adjustmentTargetError != null,
                                    supportingText = {
                                        Text(
                                            text = adjustmentTargetError
                                                ?: adjustmentSupportText,
                                            color = if (adjustmentTargetError != null) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                OutlinedTextField(
                                    value = amountText,
                                    onValueChange = { amountText = it },
                                    label = {
                                        Text(text = stringResource(R.string.record_amount_label))
                                    },
                                    singleLine = true,
                                    enabled = !uiState.isSaving && !issueAmountLocked,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                    ),
                                    isError = amountHasError,
                                    supportingText = {
                                        Text(
                                            text = amountSupportText
                                                ?: stringResource(R.string.record_amount_hint),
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
                                        text = stringResource(R.string.record_time_label),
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
                                RecordType.DEBT_LEND, RecordType.DEBT_BORROW -> {
                                    DropdownField(
                                        label = stringResource(
                                            if (recordType == RecordType.DEBT_LEND) {
                                                R.string.record_source_account
                                            } else {
                                                R.string.record_receive_account
                                            },
                                        ),
                                        selected = sourceAccounts.firstOrNull {
                                            it.id == selectedAccountId
                                        },
                                        options = sourceAccounts,
                                        optionLabel = { it.name },
                                        onSelected = { selectedAccountId = it.id },
                                        enabled = sourceAccounts.isNotEmpty() &&
                                            !uiState.isSaving,
                                    )

                                    CounterpartyField(
                                        value = counterpartyName,
                                        options = uiState.counterparties
                                            .map { it.name }
                                            .distinct(),
                                        onValueChange = { counterpartyName = it },
                                        enabled = !uiState.isSaving,
                                    )

                                    OutlinedButton(
                                        onClick = { showDueDatePicker = true },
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
                                                text = stringResource(R.string.record_due_date_label),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme
                                                    .onSurfaceVariant,
                                            )
                                            Text(
                                                text = dueDateEpoch?.let {
                                                    TimeUtils.formatDateForDisplay(it)
                                                } ?: stringResource(
                                                    R.string.common_please_select,
                                                ),
                                                style = MaterialTheme.typography.bodyLarge,
                                            )
                                        }
                                    }

                                    if (!uiState.isLoading && sourceAccounts.isEmpty()) {
                                        FieldError(
                                            stringResource(R.string.record_need_cash_account),
                                        )
                                    }
                                }

                                RecordType.DEBT_RECEIVE, RecordType.DEBT_REPAY -> {
                                    DropdownField(
                                        label = stringResource(
                                            if (recordType == RecordType.DEBT_RECEIVE) {
                                                R.string.record_receive_account
                                            } else {
                                                R.string.record_payer_account
                                            },
                                        ),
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
                                        label = stringResource(R.string.record_related_debt),
                                        selected = selectedDebt,
                                        options = debtOptions,
                                        optionLabel = { it.dropdownLabel() },
                                        onSelected = {
                                            selectedDebtIssueGroupId = it.issueGroupId
                                        },
                                        enabled = debtOptions.isNotEmpty() &&
                                            !uiState.isSaving,
                                    )

                                    if (!uiState.isLoading) {
                                        when {
                                            sourceAccounts.isEmpty() -> FieldError(
                                                stringResource(
                                                    R.string.record_need_cash_account,
                                                ),
                                            )

                                            debtOptions.isEmpty() -> FieldError(
                                                stringResource(
                                                    if (recordType ==
                                                        RecordType.DEBT_RECEIVE
                                                    ) {
                                                        R.string.record_no_open_receivable
                                                    } else {
                                                        R.string.record_no_open_payable
                                                    },
                                                ),
                                            )
                                        }
                                    }
                                }

                                RecordType.CREDIT_CARD_REPAY -> {
                                    DropdownField(
                                        label = stringResource(R.string.record_payer_account),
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
                                        label = stringResource(R.string.record_credit_card),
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
                                        FieldError(
                                            stringResource(R.string.record_need_cash_and_credit),
                                        )
                                    }
                                }

                                RecordType.REFUND -> {
                                    DropdownField(
                                        label = stringResource(R.string.record_credit_account),
                                        selected = nonInvestmentAccounts.firstOrNull {
                                            it.id == selectedAccountId
                                        },
                                        options = nonInvestmentAccounts,
                                        optionLabel = { it.name },
                                        onSelected = { selectedAccountId = it.id },
                                        enabled = nonInvestmentAccounts.isNotEmpty() &&
                                            !uiState.isSaving,
                                    )

                                    DropdownField(
                                        label = stringResource(
                                            R.string.record_related_expense_optional,
                                        ),
                                        selected = expenseOptions.firstOrNull {
                                            it.groupId == selectedExpenseGroupId
                                        },
                                        options = expenseOptions,
                                        optionLabel = { it.label },
                                        onSelected = {
                                            selectedExpenseGroupId = it.groupId
                                        },
                                        enabled = expenseOptions.isNotEmpty() &&
                                            !uiState.isSaving,
                                    )

                                    if (!uiState.isLoading && nonInvestmentAccounts.isEmpty()) {
                                        FieldError(
                                            stringResource(R.string.record_need_non_investment),
                                        )
                                    }
                                }

                                RecordType.TRANSFER -> {
                                    DropdownField(
                                        label = stringResource(R.string.record_transfer_from),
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
                                        label = stringResource(R.string.record_transfer_to),
                                        selected = targetAccounts.firstOrNull {
                                            it.id == selectedTargetAccountId
                                        },
                                        options = targetAccounts,
                                        optionLabel = { it.name },
                                        onSelected = { selectedTargetAccountId = it.id },
                                        enabled = targetAccounts.isNotEmpty() &&
                                            !uiState.isSaving,
                                    )

                                    if (!uiState.isLoading && nonCreditAccounts.size < 2) {
                                        FieldError(
                                            stringResource(R.string.record_need_two_non_credit),
                                        )
                                    }
                                }

                                RecordType.INVEST_TRADE -> {
                                    DropdownField(
                                        label = stringResource(R.string.record_investment_account),
                                        selected = investmentAccounts.firstOrNull {
                                            it.id == selectedAccountId
                                        },
                                        options = investmentAccounts,
                                        optionLabel = { it.name },
                                        onSelected = { selectedAccountId = it.id },
                                        enabled = investmentAccounts.isNotEmpty() &&
                                            !uiState.isSaving,
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = tradeSide == TradeSide.BUY,
                                            onClick = { tradeSideName = TradeSide.BUY.name },
                                            label = {
                                                Text(
                                                    text = stringResource(R.string.record_buy),
                                                )
                                            },
                                            enabled = !uiState.isSaving,
                                        )
                                        FilterChip(
                                            selected = tradeSide == TradeSide.SELL,
                                            onClick = { tradeSideName = TradeSide.SELL.name },
                                            label = {
                                                Text(
                                                    text = stringResource(R.string.record_sell),
                                                )
                                            },
                                            enabled = !uiState.isSaving,
                                        )
                                    }

                                    if (!uiState.isLoading && investmentAccounts.isEmpty()) {
                                        FieldError(
                                            stringResource(R.string.record_need_investment),
                                        )
                                    }
                                }

                                RecordType.EXPENSE, RecordType.INCOME -> {
                                    DropdownField(
                                        label = stringResource(R.string.record_account),
                                        selected = selectedAccount,
                                        options = nonInvestmentAccounts,
                                        optionLabel = { it.name },
                                        onSelected = { selectedAccountId = it.id },
                                        enabled = nonInvestmentAccounts.isNotEmpty() &&
                                            !uiState.isSaving,
                                    )

                                    DropdownField(
                                        label = stringResource(R.string.record_category),
                                        selected = selectedSubCategory,
                                        options = subCategories,
                                        optionLabel = { it.name },
                                        onSelected = {
                                            if (it.id != selectedSubCategoryId) {
                                                selectedProjectId = null
                                            }
                                            selectedSubCategoryId = it.id
                                        },
                                        enabled = !uiState.isSaving,
                                    )

                                    DropdownField(
                                        label = stringResource(R.string.record_project_optional),
                                        selected = selectedProject,
                                        options = projectOptions,
                                        optionLabel = { it.label },
                                        onSelected = { selectedProjectId = it.id },
                                        enabled = selectedSubCategory != null &&
                                            !uiState.isSaving,
                                    )

                                    when {
                                        editingSubCategoryDisabled -> FieldError(
                                            stringResource(R.string.record_category_disabled),
                                        )

                                        uiState.areSubCategoriesLoaded &&
                                            subCategories.isEmpty() -> FieldError(
                                            stringResource(R.string.record_no_categories),
                                        )

                                        !uiState.isLoading && nonInvestmentAccounts.isEmpty() ->
                                            FieldError(
                                                stringResource(R.string.record_no_accounts),
                                            )
                                    }
                                }

                                RecordType.ADJUSTMENT -> {
                                    DropdownField(
                                        label = stringResource(R.string.record_account),
                                        selected = accounts.firstOrNull {
                                            it.id == selectedAccountId
                                        },
                                        options = accounts,
                                        optionLabel = { it.name },
                                        onSelected = { selectedAccountId = it.id },
                                        enabled = accounts.isNotEmpty() &&
                                            !uiState.isSaving,
                                    )

                                    if (!uiState.isLoading && accounts.isEmpty()) {
                                        FieldError(
                                            stringResource(R.string.record_no_accounts),
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = { Text(text = stringResource(R.string.record_note_optional)) },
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

    if (showDueDatePicker) {
        RecordDatePickerDialog(
            initialEpochMillis = dueDateEpoch ?: occurredAtEpoch,
            onDismiss = { showDueDatePicker = false },
            onConfirm = { date ->
                dueDateEpoch = TimeUtils.dateToEpochMillis(date)
                showDueDatePicker = false
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(text = stringResource(R.string.record_delete_title)) },
            text = {
                Text(
                    text = if (deleteBlockedBySettlement) {
                        stringResource(R.string.record_delete_blocked)
                    } else {
                        stringResource(R.string.record_delete_message)
                    },
                )
            },
            confirmButton = {
                if (deleteBlockedBySettlement) {
                    TextButton(onClick = { showDeleteConfirm = false }) {
                        Text(text = stringResource(R.string.common_got_it))
                    }
                } else {
                    TextButton(
                        onClick = {
                            showDeleteConfirm = false
                            viewModel.delete()
                        },
                        enabled = !uiState.isSaving,
                    ) {
                        Text(
                            text = stringResource(R.string.common_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(
                        text = stringResource(
                            if (deleteBlockedBySettlement) {
                                R.string.common_close
                            } else {
                                R.string.common_cancel
                            },
                        ),
                    )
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

/**
 * 往来对象输入框：可直接输入新名字（事务内自动创建），也可从已有对象中选择。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CounterpartyField(
    value: String,
    options: List<String>,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
) {
    var expanded by remember { mutableStateOf(false) }
    val filtered = if (value.isBlank()) {
        options
    } else {
        options.filter { it.contains(value.trim(), ignoreCase = true) }
    }

    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                onValueChange(it)
                expanded = true
            },
            label = { Text(text = stringResource(R.string.record_counterparty)) },
            singleLine = true,
            enabled = enabled,
            supportingText = {
                Text(text = stringResource(R.string.record_counterparty_hint))
            },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryEditable)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded && filtered.isNotEmpty(),
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 200.dp),
        ) {
            filtered.forEach { name ->
                DropdownMenuItem(
                    text = { Text(text = name) },
                    onClick = {
                        onValueChange(name)
                        expanded = false
                    },
                )
            }
        }
    }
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
                Text(text = stringResource(R.string.common_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.common_cancel))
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
        title = { Text(text = stringResource(R.string.record_time_picker_title)) },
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
                Text(text = stringResource(R.string.common_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.common_cancel))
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
