package com.nicenote.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.nicenote.data.local.dao.AccountDao
import com.nicenote.data.local.dao.InvestmentPositionDao
import com.nicenote.data.local.dao.InvestmentTradeDao
import com.nicenote.data.local.dao.LedgerEntryDao
import com.nicenote.data.local.dao.TransferGroupDao
import com.nicenote.data.local.entity.AccountEntity
import com.nicenote.data.local.entity.InvestmentPositionEntity
import com.nicenote.data.local.entity.InvestmentTradeEntity
import com.nicenote.data.local.entity.LedgerEntryEntity
import com.nicenote.data.local.entity.TransferGroupEntity

@Database(
    entities = [
        AccountEntity::class,
        TransferGroupEntity::class,
        LedgerEntryEntity::class,
        InvestmentPositionEntity::class,
        InvestmentTradeEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class NiceNoteDatabase : RoomDatabase() {

    abstract fun accountDao(): AccountDao

    abstract fun transferGroupDao(): TransferGroupDao

    abstract fun ledgerEntryDao(): LedgerEntryDao

    abstract fun investmentPositionDao(): InvestmentPositionDao

    abstract fun investmentTradeDao(): InvestmentTradeDao
}
