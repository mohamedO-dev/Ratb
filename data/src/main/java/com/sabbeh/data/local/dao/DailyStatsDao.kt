package com.sabbeh.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.sabbeh.data.local.entity.DailyStatsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyStatsDao {
    @Query("SELECT * FROM daily_stats WHERE studyDate BETWEEN :from AND :to ORDER BY studyDate")
    fun observeBetween(from: Long, to: Long): Flow<List<DailyStatsEntity>>

    @Query("SELECT * FROM daily_stats WHERE studyDate = :studyDate")
    suspend fun getByDate(studyDate: Long): DailyStatsEntity?

    @Query("SELECT * FROM daily_stats ORDER BY studyDate")
    suspend fun getAll(): List<DailyStatsEntity>

    @Query("DELETE FROM daily_stats")
    suspend fun deleteAll()

    @Upsert
    suspend fun upsert(stats: DailyStatsEntity)

    @Upsert
    suspend fun upsertAll(stats: List<DailyStatsEntity>)
}
