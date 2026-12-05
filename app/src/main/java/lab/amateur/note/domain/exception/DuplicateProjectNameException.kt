package lab.amateur.note.domain.exception

/**
 * 同一分类（大类）下细项名称唯一，重名时拒绝写入。
 */
class DuplicateProjectNameException(projectName: String) :
    IllegalArgumentException("细项名称已存在：$projectName")
