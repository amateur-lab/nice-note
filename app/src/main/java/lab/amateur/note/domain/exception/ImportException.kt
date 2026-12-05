package lab.amateur.note.domain.exception

/**
 * CSV 导入失败：message 为可直接展示给用户的中文原因。
 * 导入在单个 Room 事务内执行，任何异常都会整体回滚。
 */
class ImportException(message: String) : Exception(message)
