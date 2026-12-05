package lab.amateur.note.domain.exception

/**
 * 资产类账户余额不足，或信用卡还款金额超过当前欠款。
 * 在事务内抛出后整笔回滚（BR-09）。
 */
class InsufficientBalanceException(message: String = "账户余额不足") :
    IllegalStateException(message)
