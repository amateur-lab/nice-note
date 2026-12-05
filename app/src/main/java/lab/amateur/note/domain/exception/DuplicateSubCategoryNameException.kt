package lab.amateur.note.domain.exception

/**
 * 同一收入/支出类型下分类名称唯一，重名时拒绝写入。
 */
class DuplicateSubCategoryNameException(subCategoryName: String) :
    IllegalArgumentException("分类名称已存在：$subCategoryName")
