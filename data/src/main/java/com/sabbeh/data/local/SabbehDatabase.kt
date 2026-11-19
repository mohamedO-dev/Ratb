package com.sabbeh.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.sabbeh.data.local.dao.BookDao
import com.sabbeh.data.local.dao.DailyStatsDao
import com.sabbeh.data.local.dao.ProgressDao
import com.sabbeh.data.local.dao.ReviewLogDao
import com.sabbeh.data.local.dao.ZekrDao
import com.sabbeh.data.local.entity.BookEntity
import com.sabbeh.data.local.entity.DailyStatsEntity
import com.sabbeh.data.local.entity.ReviewLogEntity
import com.sabbeh.data.local.entity.ZekrEntity
import com.sabbeh.data.local.entity.ZekrProgressEntity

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
abstract class SabbehDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao

    abstract fun zekrDao(): ZekrDao

    abstract fun progressDao(): ProgressDao

    abstract fun reviewLogDao(): ReviewLogDao

    abstract fun dailyStatsDao(): DailyStatsDao

    companion object {
        const val NAME = "sabbeh.db"
    }
}
