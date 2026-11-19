package com.sabbeh.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.sabbeh.data.local.entity.ZekrProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgressDao {
    @Query("SELECT * FROM zekr_progress WHERE zekrId = :zekrId")
    fun observeById(zekrId: String): Flow<ZekrProgressEntity?>

    @Query("SELECT * FROM zekr_progress WHERE zekrId = :zekrId")
    suspend fun getById(zekrId: String): ZekrProgressEntity?

    @Query("SELECT * FROM zekr_progress WHERE dueAt <= :now ORDER BY dueAt")
    fun observeDue(now: Long): Flow<List<ZekrProgressEntity>>

    @Query("SELECT COUNT(*) FROM zekr_progress WHERE dueAt <= :now")
    fun observeDueCount(now: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM zekr_progress")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(progress: ZekrProgressEntity)

    @Upsert
    suspend fun upsertAll(progress: List<ZekrProgressEntity>)
}
