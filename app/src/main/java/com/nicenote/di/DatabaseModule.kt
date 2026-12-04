package com.nicenote.di

import android.content.Context
import androidx.room.Room
import com.nicenote.data.local.NiceNoteDatabase
import com.nicenote.data.local.dao.AccountDao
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
        Room.databaseBuilder(context, NiceNoteDatabase::class.java, "nice_note.db").build()

    @Provides
    fun provideAccountDao(database: NiceNoteDatabase): AccountDao = database.accountDao()
}
