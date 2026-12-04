package com.nicenote.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.nicenote.data.local.entity.LedgerEntryEntity

@Dao
interface LedgerEntryDao {

    @Insert
    suspend fun insertAll(entries: List<LedgerEntryEntity>)

    @Query("SELECT * FROM ledger_entries WHERE group_id = :groupId ORDER BY id ASC")
    suspend fun getByGroupId(groupId: String): List<LedgerEntryEntity>

    @Query("SELECT COUNT(*) FROM ledger_entries")
    suspend fun count(): Int

    @Query("DELETE FROM ledger_entries WHERE group_id = :groupId")
    suspend fun deleteByGroupId(groupId: String): Int
}
