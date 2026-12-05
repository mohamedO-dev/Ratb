package com.ratb.data.di

import android.content.Context
import androidx.room.Room
import com.ratb.data.local.MIGRATION_1_2
import com.ratb.data.local.RatbDatabase
import com.ratb.data.local.dao.BookDao
import com.ratb.data.local.dao.DailyStatsDao
import com.ratb.data.local.dao.ProgressDao
import com.ratb.data.local.dao.ReviewLogDao
import com.ratb.data.local.dao.ZekrDao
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
    fun provideDatabase(@ApplicationContext context: Context): RatbDatabase = Room
        .databaseBuilder(
            context,
            RatbDatabase::class.java,
            RatbDatabase.NAME
        ).addMigrations(MIGRATION_1_2).build()

    @Provides
    fun provideBookDao(database: RatbDatabase): BookDao = database.bookDao()

    @Provides
    fun provideZekrDao(database: RatbDatabase): ZekrDao = database.zekrDao()

    @Provides
    fun provideProgressDao(database: RatbDatabase): ProgressDao = database.progressDao()

    @Provides
    fun provideReviewLogDao(database: RatbDatabase): ReviewLogDao = database.reviewLogDao()

    @Provides
    fun provideDailyStatsDao(database: RatbDatabase): DailyStatsDao = database.dailyStatsDao()
}
