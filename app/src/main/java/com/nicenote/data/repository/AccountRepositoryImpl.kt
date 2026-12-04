package com.nicenote.data.repository

import androidx.room.withTransaction
import com.nicenote.data.local.NiceNoteDatabase
import com.nicenote.data.local.dao.AccountDao
import com.nicenote.data.local.entity.toDomain
import com.nicenote.data.local.entity.toEntity
import com.nicenote.domain.exception.DuplicateAccountNameException
import com.nicenote.domain.model.Account
import com.nicenote.domain.repository.AccountRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class AccountRepositoryImpl @Inject constructor(
    private val accountDao: AccountDao,
    private val database: NiceNoteDatabase,
) : AccountRepository {

    override fun observeAccounts(): Flow<List<Account>> =
        accountDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun addAccount(account: Account) {
        // BR-01：账户名称在未停用账户中唯一。查重与插入必须在同一事务内完成，
        // 否则并发写入可能都通过查重。
        database.withTransaction {
            if (accountDao.countEnabledByName(account.name) > 0) {
                throw DuplicateAccountNameException(account.name)
            }
            accountDao.insert(account.toEntity())
        }
    }
}
