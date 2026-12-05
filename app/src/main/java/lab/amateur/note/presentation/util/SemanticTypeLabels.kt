package lab.amateur.note.presentation.util

import lab.amateur.note.domain.model.SemanticType

fun SemanticType.displayName(): String = when (this) {
    SemanticType.INCOME -> "收入"
    SemanticType.EXPENSE -> "支出"
    SemanticType.TRANSFER -> "转账"
    SemanticType.DEBT_LEND -> "借出"
    SemanticType.DEBT_BORROW -> "借入"
    SemanticType.DEBT_RECEIVE -> "收款"
    SemanticType.DEBT_REPAY -> "还款"
    SemanticType.CREDIT_CARD_REPAY -> "信用卡还款"
    SemanticType.REFUND -> "退款/报销"
    // 历史类型：投资划转已合并为普通转账，界面统一展示为“转账”。
    SemanticType.INVEST_TRANSFER -> "转账"
    SemanticType.INVEST_TRADE -> "投资交易"
    SemanticType.ADJUSTMENT -> "余额调整"
}
