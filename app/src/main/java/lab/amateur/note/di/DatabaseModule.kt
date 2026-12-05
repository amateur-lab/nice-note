package lab.amateur.note.di

import android.content.Context
import androidx.room.Room
import lab.amateur.note.data.local.MIGRATION_1_2
import lab.amateur.note.data.local.MIGRATION_2_3
import lab.amateur.note.data.local.MIGRATION_3_4
import lab.amateur.note.data.local.NiceNoteDatabase
import lab.amateur.note.data.local.dao.AccountDao
import lab.amateur.note.data.local.dao.CounterpartyDao
import lab.amateur.note.data.local.dao.DebtDao
import lab.amateur.note.data.local.dao.LedgerEntryDao
import lab.amateur.note.data.local.dao.ProjectDao
import lab.amateur.note.data.local.dao.SubCategoryDao
import lab.amateur.note.data.local.dao.TransferGroupDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): NiceNoteDatabase =
        Room.databaseBuilder(context, NiceNoteDatabase::class.java, "nice_note.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()

    @Provides
    fun provideAccountDao(database: NiceNoteDatabase): AccountDao = database.accountDao()

    @Provides
    fun provideTransferGroupDao(database: NiceNoteDatabase): TransferGroupDao =
        database.transferGroupDao()

    @Provides
    fun provideLedgerEntryDao(database: NiceNoteDatabase): LedgerEntryDao =
        database.ledgerEntryDao()

    @Provides
    fun provideCounterpartyDao(database: NiceNoteDatabase): CounterpartyDao =
        database.counterpartyDao()

    @Provides
    fun provideDebtDao(database: NiceNoteDatabase): DebtDao = database.debtDao()

    @Provides
    fun provideSubCategoryDao(database: NiceNoteDatabase): SubCategoryDao =
        database.subCategoryDao()

    @Provides
    fun provideProjectDao(database: NiceNoteDatabase): ProjectDao = database.projectDao()
}
