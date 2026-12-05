package lab.amateur.note.data.transaction

import androidx.room.withTransaction
import lab.amateur.note.data.local.NiceNoteDatabase
import lab.amateur.note.data.local.dao.AccountDao
import lab.amateur.note.data.local.dao.CounterpartyDao
import lab.amateur.note.data.local.dao.DebtDao
import lab.amateur.note.data.local.dao.LedgerEntryDao
import lab.amateur.note.data.local.dao.TransferGroupDao
import lab.amateur.note.data.local.entity.CounterpartyEntity
import lab.amateur.note.data.local.entity.DebtEntity
import lab.amateur.note.data.local.entity.LedgerEntryEntity
import lab.amateur.note.data.local.entity.toDomain
import lab.amateur.note.data.local.entity.toEntity
import lab.amateur.note.domain.exception.CreditLimitExceededException
import lab.amateur.note.domain.exception.InsufficientBalanceException
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.AdjustmentInput
import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.model.DebtInput
import lab.amateur.note.domain.model.DebtStatus
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.LedgerEntryDraft
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.TransferGroup
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 写操作统一入口（technical-design.md §4.1 / §4.2 / §4.3）。
 *
 * 所有写入在同一 Room 事务内完成；修改与删除都必须先反向应用旧分录与旧债务冲减，
 * 再写入新数据或删除交易组，任一步失败整笔回滚。
 *
 * 债务模块约定：
 * - 借出/借入生成一条资产账户分录，并创建 Debt(issue_group_id = group.id)；
 * - 收款/还款的 group.linkedGroupId 指向债务的 issue_group_id，冲减 settled_cents；
 * - 借贷只允许借记卡/现金账户，信用卡严格禁止参与；
 * - 已有后续收款/还款的借出/借入，禁止修改原借款金额或删除原记录。
 *
 * 退款/报销与余额调整：
 * - REFUND 只允许入账到借记卡/现金/信用卡，单条 DEBIT 分录（信用卡为减少欠款），
 *   可关联原支出交易组；
 * - ADJUSTMENT 不接收调用方分录，由事务内按目标余额计算差额生成单条分录；
 *   信用卡的 balance 表示欠款，欠款增加为 CREDIT、减少为 DEBIT，并受额度上限约束。
 */
@Singleton
class TransactionManager @Inject constructor(
    private val database: NiceNoteDatabase,
    private val accountDao: AccountDao,
    private val transferGroupDao: TransferGroupDao,
    private val ledgerEntryDao: LedgerEntryDao,
    private val counterpartyDao: CounterpartyDao,
    private val debtDao: DebtDao,
) {

    suspend fun recordGroup(
        group: TransferGroup,
        entries: List<LedgerEntryDraft>,
        debtInput: DebtInput? = null,
        adjustmentInput: AdjustmentInput? = null,
    ) {
        database.withTransaction {
            val effectiveEntries = if (group.semanticType == SemanticType.ADJUSTMENT) {
                listOf(buildAdjustmentEntry(group, entries, adjustmentInput))
            } else {
                require(adjustmentInput == null) { "仅余额调整需要提供目标余额" }
                entries
            }
            validate(group, effectiveEntries, debtInput)

            // 必须先更新余额并回读新值，再构造分录，否则 balanceAfterCents 为旧值
            val appliedEntries = effectiveEntries.map { applyEntry(it) }
            verifyAdjustmentResult(
                group = group,
                appliedEntries = appliedEntries,
                expectedBalanceCents = adjustmentInput?.targetBalanceCents,
            )
            insertGroupAndEntries(
                group = group,
                appliedEntries = appliedEntries,
                adjustmentTargetCents = adjustmentInput?.targetBalanceCents,
            )
            applyNewDebt(group, effectiveEntries, debtInput)
        }
    }

    suspend fun updateGroup(
        oldGroupId: String,
        newGroup: TransferGroup,
        newEntries: List<LedgerEntryDraft>,
        debtInput: DebtInput? = null,
        adjustmentInput: AdjustmentInput? = null,
    ) {
        require(newGroup.id == oldGroupId) { "修改交易组时 id 必须保持不变" }
        database.withTransaction {
            val oldGroup = transferGroupDao.getById(oldGroupId)?.toDomain()
                ?: throw IllegalArgumentException("交易组不存在：$oldGroupId")
            val oldEntries = ledgerEntryDao.getByGroupId(oldGroupId)

            val oldIssueDebt = if (oldGroup.semanticType.isDebtIssue()) {
                debtDao.getByIssueGroupId(oldGroupId)
            } else {
                null
            }
            val oldSettlementDebt = if (oldGroup.semanticType.isDebtSettlement()) {
                val linkedGroupId = oldGroup.linkedGroupId
                    ?: throw IllegalStateException("原收款/还款记录缺少关联债务")
                debtDao.getByIssueGroupId(linkedGroupId)
                    ?: throw IllegalStateException("原收款/还款关联的债务不存在")
            } else {
                null
            }

            // 已有后续收款的借出/借入：禁止修改原借款金额或类型，避免账务崩盘。
            if (oldIssueDebt != null && oldIssueDebt.settledCents > 0) {
                val sameType = newGroup.semanticType == oldGroup.semanticType
                val sameAmount =
                    newEntries.singleOrNull()?.amountCents == oldIssueDebt.principalCents
                require(sameType && sameAmount) {
                    "该借款已有收款/还款记录，禁止修改借款金额或类型；请先删除相关收款/还款记录"
                }
            }

            // 修改历史余额调整时，目标余额是“当时”的余额，不能以回滚后的当前余额为基准，
            // 否则会把调整之后发生的交易净影响一并抹掉。同一账户的历史调整需要以
            // 原分录写入前的余额为基准；换账户时则按新账户当前余额重新对账。
            val adjustmentBaselineCents = oldAdjustmentBaselineCents(
                oldGroup = oldGroup,
                oldEntries = oldEntries,
                newGroup = newGroup,
                adjustmentInput = adjustmentInput,
            )

            // 1. 反向应用旧分录，恢复账户余额 / 信用卡欠款
            reverseAppliedEntries(oldEntries)
            // 2. 反向冲减旧债务
            if (oldSettlementDebt != null) {
                val expectedDirection = settlementDirection(oldGroup.semanticType)
                check(
                    expectedDirection != null &&
                        oldSettlementDebt.direction == expectedDirection,
                ) { "原收款/还款关联的债务方向不匹配" }
                val restored = debtDao.unsettle(
                    oldSettlementDebt.id,
                    oldEntries.single().amountCents,
                )
                check(restored == 1) { "债务回滚失败：${oldSettlementDebt.id}" }
            }
            // 3. 删除旧交易组及其分录
            ledgerEntryDao.deleteByGroupId(oldGroupId)
            transferGroupDao.deleteById(oldGroupId)
            // 4. 此时旧影响已完全回滚，再按目标余额计算余额调整差额并校验新数据。
            //    读取回滚后的余额仅用于校验：历史调整还要叠加后续交易的净影响。
            val restoredAdjustmentBalanceCents = if (
                adjustmentBaselineCents != null
            ) {
                adjustmentInput?.accountId?.let { accountDao.getBalanceCents(it) }
            } else {
                null
            }
            val effectiveEntries = if (newGroup.semanticType == SemanticType.ADJUSTMENT) {
                listOf(
                    buildAdjustmentEntry(
                        group = newGroup,
                        entries = newEntries,
                        adjustmentInput = adjustmentInput,
                        baselineBalanceCents = adjustmentBaselineCents,
                    ),
                )
            } else {
                require(adjustmentInput == null) { "仅余额调整需要提供目标余额" }
                newEntries
            }
            validate(newGroup, effectiveEntries, debtInput)
            // 5. 应用新分录并写入
            val appliedEntries = effectiveEntries.map { applyEntry(it) }
            val expectedAdjustmentBalanceCents = if (
                newGroup.semanticType == SemanticType.ADJUSTMENT
            ) {
                val target = requireNotNull(adjustmentInput) {
                    "余额调整必须提供目标余额"
                }.targetBalanceCents
                if (adjustmentBaselineCents != null) {
                    val restored = requireNotNull(restoredAdjustmentBalanceCents) {
                        "余额调整账户余额读取失败"
                    }
                    restored + (target - adjustmentBaselineCents)
                } else {
                    target
                }
            } else {
                null
            }
            verifyAdjustmentResult(
                group = newGroup,
                appliedEntries = appliedEntries,
                expectedBalanceCents = expectedAdjustmentBalanceCents,
            )
            insertGroupAndEntries(
                group = newGroup,
                appliedEntries = appliedEntries,
                adjustmentTargetCents = adjustmentInput?.targetBalanceCents,
            )

            // 6. 按新交易组重建/调整债务
            val keepIssueDebt = oldIssueDebt != null &&
                oldIssueDebt.settledCents > 0 &&
                newGroup.semanticType == oldGroup.semanticType
            if (oldIssueDebt != null && !keepIssueDebt) {
                debtDao.deleteById(oldIssueDebt.id)
            }
            when (newGroup.semanticType) {
                SemanticType.DEBT_LEND,
                SemanticType.DEBT_BORROW -> {
                    val requiredInput = requireNotNull(debtInput) {
                        "借出/借入必须选择往来对象和约定还款日"
                    }
                    if (keepIssueDebt) {
                        updateIssueDebt(
                            oldDebt = oldIssueDebt!!,
                            group = newGroup,
                            amountCents = effectiveEntries.single().amountCents,
                            debtInput = requiredInput,
                        )
                    } else {
                        createIssueDebt(
                            group = newGroup,
                            amountCents = effectiveEntries.single().amountCents,
                            debtInput = requiredInput,
                        )
                    }
                }

                SemanticType.DEBT_RECEIVE,
                SemanticType.DEBT_REPAY -> settleDebt(
                    group = newGroup,
                    amountCents = effectiveEntries.single().amountCents,
                )

                else -> Unit
            }
        }
    }

    suspend fun deleteGroup(groupId: String) {
        database.withTransaction {
            val group = transferGroupDao.getById(groupId)?.toDomain()
                ?: throw IllegalArgumentException("交易组不存在：$groupId")
            val entries = ledgerEntryDao.getByGroupId(groupId)

            val issueDebt = if (group.semanticType.isDebtIssue()) {
                debtDao.getByIssueGroupId(groupId)
            } else {
                null
            }
            if (issueDebt != null && issueDebt.settledCents > 0) {
                throw IllegalArgumentException(
                    "该借款已有收款/还款记录，禁止删除；请先删除相关收款/还款记录",
                )
            }

            val settlementDebt = if (group.semanticType.isDebtSettlement()) {
                val linkedGroupId = group.linkedGroupId
                    ?: throw IllegalStateException("收款/还款记录缺少关联债务")
                debtDao.getByIssueGroupId(linkedGroupId)
                    ?: throw IllegalStateException("收款/还款关联的债务不存在")
            } else {
                null
            }

            // 反向应用分录恢复余额/信用卡欠款，再删除交易组与分录
            reverseAppliedEntries(entries)
            if (settlementDebt != null) {
                val expectedDirection = settlementDirection(group.semanticType)
                check(
                    expectedDirection != null &&
                        settlementDebt.direction == expectedDirection,
                ) { "收款/还款关联的债务方向不匹配" }
                val restored = debtDao.unsettle(
                    settlementDebt.id,
                    entries.single().amountCents,
                )
                check(restored == 1) { "债务回滚失败：${settlementDebt.id}" }
            }
            ledgerEntryDao.deleteByGroupId(groupId)
            transferGroupDao.deleteById(groupId)
            if (issueDebt != null) {
                debtDao.deleteById(issueDebt.id)
            }
        }
    }

    private suspend fun validate(
        group: TransferGroup,
        entries: List<LedgerEntryDraft>,
        debtInput: DebtInput?,
    ) {
        require(group.id.isNotBlank()) { "交易组 id 不能为空" }
        require(entries.isNotEmpty()) { "交易组至少需要一条分录" }
        entries.forEach { entry ->
            require(entry.amountCents > 0) { "分录金额必须大于 0" }
        }

        when (group.semanticType) {
            SemanticType.TRANSFER -> {
                val (from, to) = requireTwoEntryTransfer(entries)
                require(from.accountId != to.accountId) { "转出账户与转入账户不能相同" }
                val fromAccount = requireAccount(from.accountId)
                val toAccount = requireAccount(to.accountId)
                // 信用卡按 FR-04 不支持转账（转入/转出均不允许）
                require(fromAccount.type != AccountType.CREDIT) { "信用卡不支持转账" }
                require(toAccount.type != AccountType.CREDIT) { "信用卡不支持转账" }
            }

            SemanticType.INVEST_TRADE -> {
                require(entries.size == 1) { "投资交易只生成一条现金分录" }
                val account = requireAccount(entries.single().accountId)
                require(account.type == AccountType.INVESTMENT) { "投资交易账户必须是投资账户" }
            }

            SemanticType.REFUND -> {
                require(entries.size == 1) { "退款/报销只生成一条分录" }
                val entry = entries.single()
                require(entry.direction == EntryDirection.DEBIT) {
                    "退款/报销必须是入账账户增加或信用卡欠款减少"
                }
                val account = requireAccount(entry.accountId)
                // 退款可能原路退回信用卡：DEBIT 会减少欠款并恢复剩余额度。
                require(account.type != AccountType.INVESTMENT) {
                    "退款/报销只能入账到借记卡、现金或信用卡"
                }
            }

            SemanticType.ADJUSTMENT ->
                require(entries.size == 1) { "余额调整只生成一条分录" }

            SemanticType.DEBT_LEND,
            SemanticType.DEBT_BORROW,
            SemanticType.DEBT_RECEIVE,
            SemanticType.DEBT_REPAY -> validateDebtGroup(group, entries, debtInput)

            else -> Unit
        }
    }

    /**
     * 余额调整：以基准余额计算差额，生成唯一分录。
     * 新建调整时基准是账户当前余额；修改同一账户的历史调整时，基准是该调整
     * 写入前的余额（由 [oldAdjustmentBaselineCents] 推导），从而保留调整之后
     * 发生的其他交易净影响。信用卡的 balance 表示当前欠款：目标欠款增加生成
     * CREDIT，减少生成 DEBIT；欠款增加受信用卡额度上限约束。
     */
    private suspend fun buildAdjustmentEntry(
        group: TransferGroup,
        entries: List<LedgerEntryDraft>,
        adjustmentInput: AdjustmentInput?,
        baselineBalanceCents: Long? = null,
    ): LedgerEntryDraft {
        require(group.linkedGroupId == null) { "余额调整不能关联其他交易组" }
        require(entries.isEmpty()) { "余额调整的分录由系统根据差额自动生成" }
        val input = requireNotNull(adjustmentInput) { "余额调整必须提供目标余额" }
        require(input.targetBalanceCents >= 0) { "目标余额不能小于 0" }

        val account = requireAccount(input.accountId)
        val baseline = baselineBalanceCents ?: account.balanceCents
        val delta = input.targetBalanceCents - baseline
        require(delta != 0L) {
            if (baselineBalanceCents != null) {
                "目标余额与调整前余额相同；若要撤销该调整，请删除该记录"
            } else {
                "目标余额与当前余额相同，无需调整"
            }
        }

        val isCredit = account.type == AccountType.CREDIT
        if (isCredit && delta > 0) {
            val limit = requireNotNull(account.creditLimitCents) { "信用卡未设置额度" }
            require(input.targetBalanceCents <= limit) {
                "调整后的欠款不能超过信用卡额度"
            }
        }
        val direction = when {
            isCredit && delta > 0 -> EntryDirection.CREDIT
            isCredit -> EntryDirection.DEBIT
            delta > 0 -> EntryDirection.DEBIT
            else -> EntryDirection.CREDIT
        }
        return LedgerEntryDraft(
            accountId = account.id,
            direction = direction,
            amountCents = if (delta > 0) delta else -delta,
        )
    }

    /**
     * 余额调整结果校验：
     * - 新建调整、换账户或由其他类型改为调整时，写入后余额应等于目标；
     * - 修改同一账户的历史调整时，写入后余额 = 回滚后余额 + (目标 - 调整前余额)，
     *   即保留调整之后其他交易的净影响。
     */
    private fun verifyAdjustmentResult(
        group: TransferGroup,
        appliedEntries: List<AppliedEntry>,
        expectedBalanceCents: Long?,
    ) {
        if (group.semanticType != SemanticType.ADJUSTMENT) return
        val expected = requireNotNull(expectedBalanceCents) { "余额调整缺少预期余额" }
        check(appliedEntries.single().balanceAfterCents == expected) {
            "余额调整结果与预期余额不一致"
        }
    }

    /**
     * 历史余额调整的写入前余额：
     * 调整分录的 balance_after_cents 保存的是目标余额，减去该分录带来的有符号变化
     * 即可还原调整前的余额。仅当新旧调整指向同一账户时使用；换账户时按新账户
     * 当前余额重新对账。
     *
     * 注意：旧版本修改历史调整时曾按“回滚后的当前余额”计算目标，可能已经把当时
     * 后续交易的净影响吸收进账户余额；本方法只能还原上次写入前的基准，无法恢复
     * 更早的账户状态。
     */
    private suspend fun oldAdjustmentBaselineCents(
        oldGroup: TransferGroup,
        oldEntries: List<LedgerEntryEntity>,
        newGroup: TransferGroup,
        adjustmentInput: AdjustmentInput?,
    ): Long? {
        if (oldGroup.semanticType != SemanticType.ADJUSTMENT ||
            newGroup.semanticType != SemanticType.ADJUSTMENT ||
            adjustmentInput == null
        ) {
            return null
        }
        val oldEntry = oldEntries.singleOrNull() ?: return null
        if (oldEntry.accountId != adjustmentInput.accountId) return null
        val oldAccount = accountDao.getById(oldEntry.accountId) ?: return null
        val signedDelta = signedBalanceDeltaCents(
            accountType = oldAccount.type,
            direction = oldEntry.direction,
            amountCents = oldEntry.amountCents,
        )
        return oldEntry.balanceAfterCents - signedDelta
    }

    /**
     * 分录对 balanceCents 的有符号影响：资产账户 DEBIT 增加、CREDIT 减少；
     * 信用卡 balanceCents 表示欠款，CREDIT 增加、DEBIT 减少。
     */
    private fun signedBalanceDeltaCents(
        accountType: AccountType,
        direction: EntryDirection,
        amountCents: Long,
    ): Long = when {
        accountType == AccountType.CREDIT && direction == EntryDirection.CREDIT -> amountCents
        accountType == AccountType.CREDIT -> -amountCents
        direction == EntryDirection.DEBIT -> amountCents
        else -> -amountCents
    }

    private suspend fun validateDebtGroup(
        group: TransferGroup,
        entries: List<LedgerEntryDraft>,
        debtInput: DebtInput?,
    ) {
        require(entries.size == 1) { "借贷交易只生成一条资产账户分录" }
        val entry = entries.single()
        val account = requireAccount(entry.accountId)
        require(
            account.type == AccountType.BANK_DEBIT || account.type == AccountType.CASH,
        ) { "借贷只能使用借记卡或现金账户，信用卡不可参与" }

        when (group.semanticType) {
            SemanticType.DEBT_LEND -> {
                require(entry.direction == EntryDirection.CREDIT) { "借出必须是出款账户减少" }
                require(group.linkedGroupId == null) { "借出不能关联其他交易组" }
                requireDebtInput(debtInput)
            }

            SemanticType.DEBT_BORROW -> {
                require(entry.direction == EntryDirection.DEBIT) { "借入必须是收款账户增加" }
                require(group.linkedGroupId == null) { "借入不能关联其他交易组" }
                requireDebtInput(debtInput)
            }

            SemanticType.DEBT_RECEIVE -> {
                require(entry.direction == EntryDirection.DEBIT) { "收款必须是收款账户增加" }
                require(debtInput == null) { "收款不创建新债务" }
                validateSettlement(group, DebtDirection.LEND, entry.amountCents)
            }

            SemanticType.DEBT_REPAY -> {
                require(entry.direction == EntryDirection.CREDIT) { "还款必须是付款账户减少" }
                require(debtInput == null) { "还款不创建新债务" }
                validateSettlement(group, DebtDirection.BORROW, entry.amountCents)
            }

            else -> Unit
        }
    }

    private fun requireDebtInput(debtInput: DebtInput?) {
        val input = requireNotNull(debtInput) { "借出/借入必须选择往来对象和约定还款日" }
        require(input.counterpartyName.isNotBlank()) { "请输入往来对象" }
        require(input.dueDateEpoch > 0) { "请选择约定还款日" }
    }

    /**
     * 校验收款/还款关联的债务：必须存在、方向匹配、未结清且金额不超剩余。
     */
    private suspend fun validateSettlement(
        group: TransferGroup,
        expectedDirection: DebtDirection,
        amountCents: Long,
    ): DebtEntity {
        val issueGroupId = group.linkedGroupId
            ?: throw IllegalArgumentException("请选择要冲减的债务")
        val debt = debtDao.getByIssueGroupId(issueGroupId)
            ?: throw IllegalArgumentException("关联债务不存在")
        require(debt.direction == expectedDirection) { "债务方向与交易类型不匹配" }
        require(debt.status == DebtStatus.OPEN) { "该债务已结清" }
        require(amountCents <= debt.principalCents - debt.settledCents) {
            "金额不能超过债务未结清余额"
        }
        return debt
    }

    private suspend fun applyNewDebt(
        group: TransferGroup,
        entries: List<LedgerEntryDraft>,
        debtInput: DebtInput?,
    ) {
        when (group.semanticType) {
            SemanticType.DEBT_LEND,
            SemanticType.DEBT_BORROW -> createIssueDebt(
                group = group,
                amountCents = entries.single().amountCents,
                debtInput = requireNotNull(debtInput) { "借出/借入必须提供债务信息" },
            )

            SemanticType.DEBT_RECEIVE,
            SemanticType.DEBT_REPAY -> settleDebt(
                group = group,
                amountCents = entries.single().amountCents,
            )

            else -> Unit
        }
    }

    private suspend fun createIssueDebt(
        group: TransferGroup,
        amountCents: Long,
        debtInput: DebtInput,
    ) {
        val direction = when (group.semanticType) {
            SemanticType.DEBT_LEND -> DebtDirection.LEND
            SemanticType.DEBT_BORROW -> DebtDirection.BORROW
            else -> error("非借出/借入交易不能创建债务")
        }
        val counterparty = findOrCreateCounterparty(debtInput.counterpartyName)
        debtDao.insert(
            DebtEntity(
                id = UUID.randomUUID().toString(),
                counterpartyId = counterparty.id,
                direction = direction,
                principalCents = amountCents,
                settledCents = 0L,
                dueDateEpoch = debtInput.dueDateEpoch,
                issueGroupId = group.id,
                status = DebtStatus.OPEN,
                note = group.note,
            ),
        )
    }

    private suspend fun updateIssueDebt(
        oldDebt: DebtEntity,
        group: TransferGroup,
        amountCents: Long,
        debtInput: DebtInput,
    ) {
        val counterparty = findOrCreateCounterparty(debtInput.counterpartyName)
        val updated = debtDao.updateIssuedDebt(
            debtId = oldDebt.id,
            counterpartyId = counterparty.id,
            principalCents = amountCents,
            dueDateEpoch = debtInput.dueDateEpoch,
            note = group.note,
        )
        check(updated == 1) { "债务更新失败：${oldDebt.id}" }
    }

    private suspend fun settleDebt(
        group: TransferGroup,
        amountCents: Long,
    ) {
        val expectedDirection = settlementDirection(group.semanticType)
            ?: error("非收款/还款交易不能冲减债务")
        val debt = validateSettlement(group, expectedDirection, amountCents)
        val updated = debtDao.settle(debt.id, debt.direction, amountCents)
        check(updated == 1) { "债务冲减失败：${debt.id}" }
    }

    private fun settlementDirection(semanticType: SemanticType): DebtDirection? =
        when (semanticType) {
            SemanticType.DEBT_RECEIVE -> DebtDirection.LEND
            SemanticType.DEBT_REPAY -> DebtDirection.BORROW
            else -> null
        }

    private suspend fun findOrCreateCounterparty(name: String): CounterpartyEntity {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "往来对象名称不能为空" }
        counterpartyDao.getByName(trimmed)?.let { return it }
        val entity = CounterpartyEntity(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            note = "",
        )
        counterpartyDao.insert(entity)
        return entity
    }

    private fun requireTwoEntryTransfer(
        entries: List<LedgerEntryDraft>,
    ): Pair<LedgerEntryDraft, LedgerEntryDraft> {
        require(entries.size == 2) { "转账必须生成两条分录" }
        val credit = entries.firstOrNull { it.direction == EntryDirection.CREDIT }
            ?: throw IllegalArgumentException("转账缺少转出分录")
        val debit = entries.firstOrNull { it.direction == EntryDirection.DEBIT }
            ?: throw IllegalArgumentException("转账缺少转入分录")
        require(credit.amountCents == debit.amountCents) { "转出与转入金额必须一致" }
        return credit to debit
    }

    private suspend fun requireAccount(accountId: String) =
        accountDao.getById(accountId)
            ?: throw IllegalArgumentException("账户不存在：$accountId")

    private suspend fun reverseAppliedEntries(entries: List<LedgerEntryEntity>) {
        entries.forEach { entry ->
            applyEntry(
                LedgerEntryDraft(
                    accountId = entry.accountId,
                    direction = entry.direction.reversed(),
                    amountCents = entry.amountCents,
                ),
            )
        }
    }

    private suspend fun insertGroupAndEntries(
        group: TransferGroup,
        appliedEntries: List<AppliedEntry>,
        adjustmentTargetCents: Long? = null,
    ) {
        transferGroupDao.insert(group.toEntity())
        ledgerEntryDao.insertAll(
            appliedEntries.map { applied ->
                LedgerEntryEntity(
                    id = UUID.randomUUID().toString(),
                    groupId = group.id,
                    accountId = applied.accountId,
                    direction = applied.direction,
                    amountCents = applied.amountCents,
                    // 余额调整分录保存逻辑目标余额：历史调整被修改后，当前余额可能
                    // 还叠加了后续交易，但编辑表单需要回填“当时的目标”。其他类型
                    // 继续保存实际写入后的余额。
                    balanceAfterCents = adjustmentTargetCents ?: applied.balanceAfterCents,
                    occurredAtEpoch = group.occurredAtEpoch,
                )
            },
        )
    }

    private suspend fun applyEntry(draft: LedgerEntryDraft): AppliedEntry {
        val account = accountDao.getById(draft.accountId)
            ?: throw IllegalArgumentException("账户不存在：${draft.accountId}")

        val updatedRows = when {
            account.type == AccountType.CREDIT && draft.direction == EntryDirection.CREDIT ->
                accountDao.increaseCreditDebt(account.id, draft.amountCents)

            account.type == AccountType.CREDIT ->
                accountDao.decreaseCreditDebt(account.id, draft.amountCents)

            draft.direction == EntryDirection.CREDIT ->
                accountDao.decreaseAssetBalance(account.id, draft.amountCents)

            else ->
                accountDao.increaseAssetBalance(account.id, draft.amountCents)
        }

        if (updatedRows == 0) {
            when {
                account.type == AccountType.CREDIT && draft.direction == EntryDirection.CREDIT ->
                    throw CreditLimitExceededException()

                account.type == AccountType.CREDIT && draft.direction == EntryDirection.DEBIT ->
                    throw InsufficientBalanceException("信用卡当前欠款不足")

                else ->
                    throw InsufficientBalanceException()
            }
        }

        val balanceAfterCents = accountDao.getBalanceCents(account.id)
            ?: throw IllegalStateException("账户余额读取失败：${account.id}")

        return AppliedEntry(
            accountId = account.id,
            direction = draft.direction,
            amountCents = draft.amountCents,
            balanceAfterCents = balanceAfterCents,
        )
    }

    private fun SemanticType.isDebtIssue(): Boolean =
        this == SemanticType.DEBT_LEND || this == SemanticType.DEBT_BORROW

    private fun SemanticType.isDebtSettlement(): Boolean =
        this == SemanticType.DEBT_RECEIVE || this == SemanticType.DEBT_REPAY

    private data class AppliedEntry(
        val accountId: String,
        val direction: EntryDirection,
        val amountCents: Long,
        val balanceAfterCents: Long,
    )
}
