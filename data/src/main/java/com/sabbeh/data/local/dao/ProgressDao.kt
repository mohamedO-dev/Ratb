package com.sabbeh.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.sabbeh.data.local.entity.ZekrProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
@Suppress("TooManyFunctions")
interface ProgressDao {
    @Query("SELECT * FROM zekr_progress WHERE zekrId = :zekrId")
    fun observeById(zekrId: String): Flow<ZekrProgressEntity?>

    @Query("SELECT * FROM zekr_progress WHERE zekrId = :zekrId")
    suspend fun getById(zekrId: String): ZekrProgressEntity?

    @Query("SELECT * FROM zekr_progress ORDER BY dueAt")
    fun observeAll(): Flow<List<ZekrProgressEntity>>

    @Query("SELECT * FROM zekr_progress")
    suspend fun getAll(): List<ZekrProgressEntity>

    @Query("SELECT * FROM zekr_progress WHERE dueAt <= :now ORDER BY dueAt")
    fun observeDue(now: Long): Flow<List<ZekrProgressEntity>>

    @Query("SELECT COUNT(*) FROM zekr_progress WHERE dueAt <= :now")
    fun observeDueCount(now: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM zekr_progress")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM zekr_progress WHERE state IN ('LEARNING', 'LAPSED')")
    fun observeLearningCount(): Flow<Int>

    @Query("SELECT * FROM zekr_progress WHERE state IN ('REVIEW', 'MASTERED')")
    fun observeFar(): Flow<List<ZekrProgressEntity>>

    @Query(
        "SELECT COUNT(*) FROM zekr_progress WHERE state IN ('REVIEW', 'MASTERED') AND dueAt <= :now"
    )
    fun observeDueReviewCount(now: Long): Flow<Int>

    @Upsert
    suspend fun upsert(progress: ZekrProgressEntity)

    @Upsert
    suspend fun upsertAll(progress: List<ZekrProgressEntity>)
}
