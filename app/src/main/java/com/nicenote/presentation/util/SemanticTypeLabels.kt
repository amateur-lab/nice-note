package com.nicenote.presentation.util

import com.nicenote.domain.model.SemanticType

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
    SemanticType.INVEST_TRANSFER -> "投资划转"
    SemanticType.INVEST_TRADE -> "投资交易"
    SemanticType.ADJUSTMENT -> "余额调整"
}
