package lab.amateur.note.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import lab.amateur.note.data.local.dao.AccountDao
import lab.amateur.note.data.local.dao.CounterpartyDao
import lab.amateur.note.data.local.dao.DebtDao
import lab.amateur.note.data.local.dao.LedgerEntryDao
import lab.amateur.note.data.local.dao.ProjectDao
import lab.amateur.note.data.local.dao.SubCategoryDao
import lab.amateur.note.data.local.dao.TransferGroupDao
import lab.amateur.note.data.local.entity.AccountEntity
import lab.amateur.note.data.local.entity.CounterpartyEntity
import lab.amateur.note.data.local.entity.DebtEntity
import lab.amateur.note.data.local.entity.LedgerEntryEntity
import lab.amateur.note.data.local.entity.ProjectEntity
import lab.amateur.note.data.local.entity.SubCategoryEntity
import lab.amateur.note.data.local.entity.TransferGroupEntity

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
