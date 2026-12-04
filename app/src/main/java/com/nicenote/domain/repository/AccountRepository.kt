package com.nicenote.domain.repository

import com.nicenote.domain.model.Account
import kotlinx.coroutines.flow.Flow

interface AccountRepository {

    fun observeAccounts(): Flow<List<Account>>

    suspend fun addAccount(account: Account)
}
