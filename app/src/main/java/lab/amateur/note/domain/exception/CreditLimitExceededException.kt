package lab.amateur.note.domain.exception

/**
 * 信用卡消费后欠款将超过额度（BR-03），事务整笔回滚。
 */
class CreditLimitExceededException(message: String = "信用卡额度不足") :
    IllegalStateException(message)
