package com.sabbeh.data.di

import com.sabbeh.data.content.BundledContentSeederImpl
import com.sabbeh.data.importer.ImportRepositoryImpl
import com.sabbeh.data.repository.BackupRepositoryImpl
import com.sabbeh.data.repository.BookRepositoryImpl
import com.sabbeh.data.repository.ProgressRepositoryImpl
import com.sabbeh.data.repository.ReviewRepositoryImpl
import com.sabbeh.data.repository.ZekrRepositoryImpl
import com.sabbeh.domain.content.BundledContentSeeder
import com.sabbeh.domain.importer.ImportRepository
import com.sabbeh.domain.repository.BackupRepository
import com.sabbeh.domain.repository.BookRepository
import com.sabbeh.domain.repository.ProgressRepository
import com.sabbeh.domain.repository.ReviewRepository
import com.sabbeh.domain.repository.ZekrRepository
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
    abstract fun bindBookRepository(repository: BookRepositoryImpl): BookRepository

    @Binds
    @Singleton
    abstract fun bindZekrRepository(repository: ZekrRepositoryImpl): ZekrRepository

    @Binds
    @Singleton
    abstract fun bindReviewRepository(repository: ReviewRepositoryImpl): ReviewRepository

    @Binds
    @Singleton
    abstract fun bindProgressRepository(repository: ProgressRepositoryImpl): ProgressRepository

    @Binds
    @Singleton
    abstract fun bindImportRepository(repository: ImportRepositoryImpl): ImportRepository

    @Binds
    @Singleton
    abstract fun bindBackupRepository(repository: BackupRepositoryImpl): BackupRepository

    @Binds
    @Singleton
    abstract fun bindBundledContentSeeder(seeder: BundledContentSeederImpl): BundledContentSeeder
}
