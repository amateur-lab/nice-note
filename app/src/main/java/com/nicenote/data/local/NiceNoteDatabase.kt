package com.nicenote.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.nicenote.data.local.dao.AccountDao
import com.nicenote.data.local.entity.AccountEntity

@Database(
    entities = [AccountEntity::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class NiceNoteDatabase : RoomDatabase() {

    abstract fun accountDao(): AccountDao
}
