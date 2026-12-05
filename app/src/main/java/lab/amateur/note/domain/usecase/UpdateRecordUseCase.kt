package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.AdjustmentInput
import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.DebtInput
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.LedgerEntryDraft
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.TradeSide
import lab.amateur.note.domain.model.TransferGroup
import lab.amateur.note.domain.repository.TransactionRepository
import lab.amateur.note.domain.util.TimeUtils
import javax.inject.Inject

/**
 * 修改交易组：保留原 id，允许更新发生时间；由 TransactionManager 在同一事务内
 * 反向回滚旧分录影响后再应用新分录。投资交易同样只重建单条现金分录。
 */
class UpdateRecordUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        groupId: String,
        occurredAtEpoch: Long,
        semanticType: SemanticType,
        accountId: String,
        targetAccountId: String?,
        amountCents: Long,
        subCategoryId: String?,
        projectId: String?,
        linkedGroupId: String?,
        note: String,
        tradeSide: TradeSide? = null,
        counterpartyName: String? = null,
        dueDateEpoch: Long? = null,
        targetBalanceCents: Long? = null,
    ) {
        // 历史“投资划转”统一按转账处理，保存后语义类型迁移为 TRANSFER。
        val normalizedType = if (semanticType == SemanticType.INVEST_TRANSFER) {
            SemanticType.TRANSFER
        } else {
            semanticType
        }

        // 余额调整不直接输入金额，金额与分录方向由事务内按目标余额差额生成。
        if (normalizedType != SemanticType.ADJUSTMENT) {
            require(amountCents > 0) { "金额必须大于 0" }
        }

        val category = when (normalizedType) {
            SemanticType.EXPENSE -> Category.EXPENSE
            SemanticType.INCOME -> Category.INCOME
            SemanticType.CREDIT_CARD_REPAY -> Category.CREDIT_CARD_REPAY
            SemanticType.TRANSFER -> Category.TRANSFER
            SemanticType.INVEST_TRANSFER -> Category.TRANSFER
            SemanticType.INVEST_TRADE -> Category.INVEST_TRADE
            SemanticType.DEBT_LEND -> Category.DEBT_LEND
            SemanticType.DEBT_BORROW -> Category.DEBT_BORROW
            SemanticType.DEBT_RECEIVE -> Category.DEBT_RECEIVE
            SemanticType.DEBT_REPAY -> Category.DEBT_REPAY
            SemanticType.REFUND -> Category.REFUND
            SemanticType.ADJUSTMENT -> Category.ADJUSTMENT
        }

        val isDebtIssue = normalizedType == SemanticType.DEBT_LEND ||
            normalizedType == SemanticType.DEBT_BORROW
        val isDebtSettlement = normalizedType == SemanticType.DEBT_RECEIVE ||
            normalizedType == SemanticType.DEBT_REPAY
        val effectiveLinkedGroupId = when {
            isDebtSettlement -> requireNotNull(linkedGroupId) { "请选择要冲减的债务" }
            isDebtIssue -> null
            normalizedType == SemanticType.REFUND -> linkedGroupId?.takeIf { it.isNotBlank() }
            normalizedType == SemanticType.ADJUSTMENT -> null
            else -> linkedGroupId
        }
        val debtInput = if (isDebtIssue) {
            DebtInput(
                counterpartyName = requireNotNull(counterpartyName?.trim()?.takeIf {
                    it.isNotEmpty()
                }) { "请输入往来对象" },
                dueDateEpoch = requireNotNull(dueDateEpoch) { "请选择约定还款日" },
            )
        } else {
            null
        }
        val adjustmentInput = if (normalizedType == SemanticType.ADJUSTMENT) {
            val target = requireNotNull(targetBalanceCents) { "请输入目标余额" }
            require(target >= 0) { "目标余额不能小于 0" }
            AdjustmentInput(accountId = accountId, targetBalanceCents = target)
        } else {
            null
        }

        val entries = when (normalizedType) {
            SemanticType.CREDIT_CARD_REPAY -> {
                val cardId = requireNotNull(targetAccountId) { "请选择要还款的信用卡" }
                require(cardId != accountId) { "付款账户与信用卡不能相同" }
                listOf(
                    LedgerEntryDraft(
                        accountId = accountId,
                        direction = EntryDirection.CREDIT,
                        amountCents = amountCents,
                    ),
                    LedgerEntryDraft(
                        accountId = cardId,
                        direction = EntryDirection.DEBIT,
                        amountCents = amountCents,
                    ),
                )
            }

            SemanticType.TRANSFER -> {
                val toAccountId = requireNotNull(targetAccountId) { "请选择转入账户" }
                require(toAccountId != accountId) { "转出账户与转入账户不能相同" }
                listOf(
                    LedgerEntryDraft(
                        accountId = accountId,
                        direction = EntryDirection.CREDIT,
                        amountCents = amountCents,
                    ),
                    LedgerEntryDraft(
                        accountId = toAccountId,
                        direction = EntryDirection.DEBIT,
                        amountCents = amountCents,
                    ),
                )
            }

            SemanticType.INVEST_TRADE -> {
                val side = requireNotNull(tradeSide) { "请选择买卖方向" }
                listOf(
                    LedgerEntryDraft(
                        accountId = accountId,
                        direction = if (side == TradeSide.BUY) {
                            EntryDirection.CREDIT
                        } else {
                            EntryDirection.DEBIT
                        },
                        amountCents = amountCents,
                    ),
                )
            }

            SemanticType.DEBT_LEND,
            SemanticType.DEBT_REPAY -> listOf(
                LedgerEntryDraft(
                    accountId = accountId,
                    direction = EntryDirection.CREDIT,
                    amountCents = amountCents,
                ),
            )

            SemanticType.DEBT_BORROW,
            SemanticType.DEBT_RECEIVE -> listOf(
                LedgerEntryDraft(
                    accountId = accountId,
                    direction = EntryDirection.DEBIT,
                    amountCents = amountCents,
                ),
            )

            SemanticType.REFUND -> listOf(
                LedgerEntryDraft(
                    accountId = accountId,
                    direction = EntryDirection.DEBIT,
                    amountCents = amountCents,
                ),
            )

            // 余额调整的分录由 TransactionManager 在事务内按目标余额差额生成。
            SemanticType.ADJUSTMENT -> emptyList()

            else -> listOf(
                LedgerEntryDraft(
                    accountId = accountId,
                    direction = if (normalizedType == SemanticType.EXPENSE) {
                        EntryDirection.CREDIT
                    } else {
                        EntryDirection.DEBIT
                    },
                    amountCents = amountCents,
                ),
            )
        }

        transactionRepository.updateGroup(
            oldGroupId = groupId,
            newGroup = TransferGroup(
                id = groupId,
                timestampText = TimeUtils.formatTimestampText(occurredAtEpoch),
                occurredAtEpoch = occurredAtEpoch,
                semanticType = normalizedType,
                category = category,
                subCategoryId = subCategoryId,
                projectId = projectId,
                note = note.trim(),
                linkedGroupId = effectiveLinkedGroupId,
            ),
            entries = entries,
            debtInput = debtInput,
            adjustmentInput = adjustmentInput,
        )
    }
}
