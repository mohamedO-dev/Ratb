package com.ratb.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.ratb.data.local.dao.BookDao
import com.ratb.data.local.dao.DailyStatsDao
import com.ratb.data.local.dao.ProgressDao
import com.ratb.data.local.dao.ReviewLogDao
import com.ratb.data.local.dao.ZekrDao
import com.ratb.data.local.entity.BookEntity
import com.ratb.data.local.entity.DailyStatsEntity
import com.ratb.data.local.entity.ReviewLogEntity
import com.ratb.data.local.entity.ZekrEntity
import com.ratb.data.local.entity.ZekrProgressEntity

@Database(
    entities = [
        BookEntity::class,
        ZekrEntity::class,
        ZekrProgressEntity::class,
        ReviewLogEntity::class,
        DailyStatsEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class RatbDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao

    abstract fun zekrDao(): ZekrDao

    abstract fun progressDao(): ProgressDao

    abstract fun reviewLogDao(): ReviewLogDao

    abstract fun dailyStatsDao(): DailyStatsDao

    companion object {
        const val NAME = "ratb.db"
    }
}
