package com.ratb.data.di

import com.ratb.data.content.BundledContentSeederImpl
import com.ratb.data.importer.ImportRepositoryImpl
import com.ratb.data.repository.BackupRepositoryImpl
import com.ratb.data.repository.BookRepositoryImpl
import com.ratb.data.repository.ProgressRepositoryImpl
import com.ratb.data.repository.ReviewRepositoryImpl
import com.ratb.data.repository.ZekrRepositoryImpl
import com.ratb.domain.content.BundledContentSeeder
import com.ratb.domain.importer.ImportRepository
import com.ratb.domain.repository.BackupRepository
import com.ratb.domain.repository.BookRepository
import com.ratb.domain.repository.ProgressRepository
import com.ratb.domain.repository.ReviewRepository
import com.ratb.domain.repository.ZekrRepository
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
