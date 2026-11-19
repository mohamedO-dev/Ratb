package com.sabbeh.data.di

import android.content.Context
import androidx.room.Room
import com.sabbeh.data.local.MIGRATION_1_2
import com.sabbeh.data.local.SabbehDatabase
import com.sabbeh.data.local.dao.BookDao
import com.sabbeh.data.local.dao.DailyStatsDao
import com.sabbeh.data.local.dao.ProgressDao
import com.sabbeh.data.local.dao.ReviewLogDao
import com.sabbeh.data.local.dao.ZekrDao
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
    fun provideDatabase(@ApplicationContext context: Context): SabbehDatabase = Room
        .databaseBuilder(
            context,
            SabbehDatabase::class.java,
            SabbehDatabase.NAME
        ).addMigrations(MIGRATION_1_2).build()

    @Provides
    fun provideBookDao(database: SabbehDatabase): BookDao = database.bookDao()

    @Provides
    fun provideZekrDao(database: SabbehDatabase): ZekrDao = database.zekrDao()

    @Provides
    fun provideProgressDao(database: SabbehDatabase): ProgressDao = database.progressDao()

    @Provides
    fun provideReviewLogDao(database: SabbehDatabase): ReviewLogDao = database.reviewLogDao()

    @Provides
    fun provideDailyStatsDao(database: SabbehDatabase): DailyStatsDao = database.dailyStatsDao()
}
