package com.nicenote.di

import com.nicenote.data.repository.AccountRepositoryImpl
import com.nicenote.data.repository.DashboardRepositoryImpl
import com.nicenote.data.repository.ExportRepositoryImpl
import com.nicenote.data.repository.TransactionRepositoryImpl
import com.nicenote.domain.repository.AccountRepository
import com.nicenote.domain.repository.DashboardRepository
import com.nicenote.domain.repository.ExportRepository
import com.nicenote.domain.repository.TransactionRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindAccountRepository(impl: AccountRepositoryImpl): AccountRepository

    @Binds
    @Singleton
    abstract fun bindTransactionRepository(
        impl: TransactionRepositoryImpl,
    ): TransactionRepository

    @Binds
    @Singleton
    abstract fun bindDashboardRepository(
        impl: DashboardRepositoryImpl,
    ): DashboardRepository

    @Binds
    @Singleton
    abstract fun bindExportRepository(impl: ExportRepositoryImpl): ExportRepository
}
