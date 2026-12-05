package lab.amateur.note.data.repository

import lab.amateur.note.data.local.dao.CounterpartyDao
import lab.amateur.note.data.local.dao.DebtDao
import lab.amateur.note.data.local.entity.toDomain
import lab.amateur.note.data.local.model.OpenDebtRow
import lab.amateur.note.domain.model.Counterparty
import lab.amateur.note.domain.model.DebtItem
import lab.amateur.note.domain.model.DebtStatus
import lab.amateur.note.domain.repository.DebtRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class DebtRepositoryImpl @Inject constructor(
    private val counterpartyDao: CounterpartyDao,
    private val debtDao: DebtDao,
) : DebtRepository {

    override fun observeCounterparties(): Flow<List<Counterparty>> =
        counterpartyDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeOpenDebts(): Flow<List<DebtItem>> =
        debtDao.observeOpenDebts().map { rows -> rows.map { it.toItem() } }

    private fun OpenDebtRow.toItem(): DebtItem = DebtItem(
        debtId = id,
        issueGroupId = issueGroupId,
        counterpartyId = counterpartyId,
        counterpartyName = counterpartyName,
        direction = direction,
        principalCents = principalCents,
        settledCents = settledCents,
        dueDateEpoch = dueDateEpoch,
        status = DebtStatus.OPEN,
    )
}
