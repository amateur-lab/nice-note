package lab.amateur.note.domain.repository

import lab.amateur.note.domain.model.Counterparty
import lab.amateur.note.domain.model.DebtItem
import kotlinx.coroutines.flow.Flow

/**
 * 债务读取仓储：表单向下拉与往来对象提供数据。
 * 写入统一经 TransactionRepository → TransactionManager 在事务内完成。
 */
interface DebtRepository {

    fun observeCounterparties(): Flow<List<Counterparty>>

    /**
     * 当前未结清债务（OPEN 且本金 > 已结清），按到期日与往来对象排序。
     */
    fun observeOpenDebts(): Flow<List<DebtItem>>
}
