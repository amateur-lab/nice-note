package lab.amateur.note.di

import lab.amateur.note.data.repository.AccountRepositoryImpl
import lab.amateur.note.data.repository.DashboardRepositoryImpl
import lab.amateur.note.data.repository.DebtRepositoryImpl
import lab.amateur.note.data.repository.CsvImportRepositoryImpl
import lab.amateur.note.data.repository.ExportRepositoryImpl
import lab.amateur.note.data.repository.ProjectRepositoryImpl
import lab.amateur.note.data.repository.SubCategoryRepositoryImpl
import lab.amateur.note.data.repository.TransactionRepositoryImpl
import lab.amateur.note.data.settings.SeedStateStore
import lab.amateur.note.domain.repository.AccountRepository
import lab.amateur.note.domain.repository.DashboardRepository
import lab.amateur.note.domain.repository.DebtRepository
import lab.amateur.note.domain.repository.ExportRepository
import lab.amateur.note.domain.repository.ImportRepository
import lab.amateur.note.domain.repository.ProjectRepository
import lab.amateur.note.domain.repository.SeedStateRepository
import lab.amateur.note.domain.repository.SubCategoryRepository
import lab.amateur.note.domain.repository.TransactionRepository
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

    @Binds
    @Singleton
    abstract fun bindSeedStateRepository(impl: SeedStateStore): SeedStateRepository
}
