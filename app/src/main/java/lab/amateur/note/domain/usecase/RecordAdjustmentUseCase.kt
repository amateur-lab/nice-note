package lab.amateur.note.domain.usecase

import lab.amateur.note.domain.model.AdjustmentInput
import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.TransferGroup
import lab.amateur.note.domain.repository.TransactionRepository
import lab.amateur.note.domain.util.TransferGroupIdGenerator
import javax.inject.Inject

/**
 * 余额调整（ADJUSTMENT）：用户输入调整后余额，系统在事务内计算差额并生成单条分录。
 * - 资产账户：差额 > 0 生成 DEBIT，差额 < 0 生成 CREDIT；
 * - 信用卡账户：balance 为欠款，差额 > 0（欠款增加）生成 CREDIT，差额 < 0 生成 DEBIT；
 * - 差额为 0 拒绝保存；信用卡调整后的欠款不得超过总额度。
 * 不计入收支统计。
 */
class RecordAdjustmentUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        accountId: String,
        targetBalanceCents: Long,
        note: String,
        occurredAtEpoch: Long,
    ) {
        require(targetBalanceCents >= 0) { "目标余额不能小于 0" }

        val generated = TransferGroupIdGenerator.generate(occurredAtEpoch)

        transactionRepository.recordGroup(
            group = TransferGroup(
                id = generated.id,
                timestampText = generated.timestampText,
                occurredAtEpoch = occurredAtEpoch,
                semanticType = SemanticType.ADJUSTMENT,
                category = Category.ADJUSTMENT,
                subCategoryId = null,
                projectId = null,
                note = note.trim(),
                linkedGroupId = null,
            ),
            entries = emptyList(),
            adjustmentInput = AdjustmentInput(
                accountId = accountId,
                targetBalanceCents = targetBalanceCents,
            ),
        )
    }
}
