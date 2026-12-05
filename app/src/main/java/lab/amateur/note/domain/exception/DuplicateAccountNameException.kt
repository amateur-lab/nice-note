package lab.amateur.note.domain.exception

/**
 * BR-01：账户名称在未停用账户中唯一，重名时拒绝写入。
 */
class DuplicateAccountNameException(accountName: String) :
    IllegalArgumentException("账户名称已存在：$accountName")
