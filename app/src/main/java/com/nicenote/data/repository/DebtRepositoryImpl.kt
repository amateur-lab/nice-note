package com.nicenote.data.repository

import com.nicenote.data.local.dao.CounterpartyDao
import com.nicenote.data.local.dao.DebtDao
import com.nicenote.data.local.entity.toDomain
import com.nicenote.data.local.model.OpenDebtRow
import com.nicenote.domain.model.Counterparty
import com.nicenote.domain.model.DebtItem
import com.nicenote.domain.model.DebtStatus
import com.nicenote.domain.repository.DebtRepository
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
