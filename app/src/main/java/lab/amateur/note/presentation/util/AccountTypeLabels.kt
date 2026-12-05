package lab.amateur.note.presentation.util

import lab.amateur.note.domain.model.AccountType

fun AccountType.displayName(): String = when (this) {
    AccountType.BANK_DEBIT -> "借记卡"
    AccountType.CASH -> "现金"
    AccountType.CREDIT -> "信用卡"
    AccountType.INVESTMENT -> "投资"
}
