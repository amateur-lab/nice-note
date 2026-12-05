package com.nicenote.di

import com.nicenote.data.repository.AccountRepositoryImpl
import com.nicenote.data.repository.DashboardRepositoryImpl
import com.nicenote.data.repository.DebtRepositoryImpl
import com.nicenote.data.repository.CsvImportRepositoryImpl
import com.nicenote.data.repository.ExportRepositoryImpl
import com.nicenote.data.repository.ProjectRepositoryImpl
import com.nicenote.data.repository.SubCategoryRepositoryImpl
import com.nicenote.data.repository.TransactionRepositoryImpl
import com.nicenote.domain.repository.AccountRepository
import com.nicenote.domain.repository.DashboardRepository
import com.nicenote.domain.repository.DebtRepository
import com.nicenote.domain.repository.ExportRepository
import com.nicenote.domain.repository.ImportRepository
import com.nicenote.domain.repository.ProjectRepository
import com.nicenote.domain.repository.SubCategoryRepository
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

    @Binds
    @Singleton
    abstract fun bindImportRepository(impl: CsvImportRepositoryImpl): ImportRepository

    @Binds
    @Singleton
    abstract fun bindDebtRepository(impl: DebtRepositoryImpl): DebtRepository

    @Binds
    @Singleton
    abstract fun bindSubCategoryRepository(
        impl: SubCategoryRepositoryImpl,
    ): SubCategoryRepository

    @Binds
    @Singleton
    abstract fun bindProjectRepository(impl: ProjectRepositoryImpl): ProjectRepository
}
