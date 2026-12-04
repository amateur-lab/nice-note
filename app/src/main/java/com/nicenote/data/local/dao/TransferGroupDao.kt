package com.nicenote.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nicenote.data.local.entity.TransferGroupEntity

@Dao
interface TransferGroupDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(group: TransferGroupEntity)

    @Query("SELECT * FROM transfer_groups WHERE id = :id")
    suspend fun getById(id: String): TransferGroupEntity?

    @Query("SELECT COUNT(*) FROM transfer_groups")
    suspend fun count(): Int
}
