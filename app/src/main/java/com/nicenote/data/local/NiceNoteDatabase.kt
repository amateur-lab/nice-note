package com.nicenote.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.nicenote.data.local.dao.AccountDao
import com.nicenote.data.local.dao.CounterpartyDao
import com.nicenote.data.local.dao.DebtDao
import com.nicenote.data.local.dao.LedgerEntryDao
import com.nicenote.data.local.dao.ProjectDao
import com.nicenote.data.local.dao.SubCategoryDao
import com.nicenote.data.local.dao.TransferGroupDao
import com.nicenote.data.local.entity.AccountEntity
import com.nicenote.data.local.entity.CounterpartyEntity
import com.nicenote.data.local.entity.DebtEntity
import com.nicenote.data.local.entity.LedgerEntryEntity
import com.nicenote.data.local.entity.ProjectEntity
import com.nicenote.data.local.entity.SubCategoryEntity
import com.nicenote.data.local.entity.TransferGroupEntity

@Database(
    entities = [
        AccountEntity::class,
        TransferGroupEntity::class,
        LedgerEntryEntity::class,
        CounterpartyEntity::class,
        DebtEntity::class,
        SubCategoryEntity::class,
        ProjectEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class NiceNoteDatabase : RoomDatabase() {

    abstract fun accountDao(): AccountDao

    abstract fun transferGroupDao(): TransferGroupDao

    abstract fun ledgerEntryDao(): LedgerEntryDao

    abstract fun counterpartyDao(): CounterpartyDao

    abstract fun debtDao(): DebtDao

    abstract fun subCategoryDao(): SubCategoryDao

    abstract fun projectDao(): ProjectDao
}
