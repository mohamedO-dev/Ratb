package com.sabbeh.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.sabbeh.data.local.entity.ReviewLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReviewLogDao {
    @Query("SELECT * FROM review_logs ORDER BY reviewedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ReviewLogEntity>>

    @Query(
        "SELECT * FROM review_logs WHERE reviewedAt >= :from AND reviewedAt < :to ORDER BY reviewedAt"
    )
    fun observeBetween(from: Long, to: Long): Flow<List<ReviewLogEntity>>

    @Query("SELECT COUNT(*) FROM review_logs WHERE reviewedAt >= :from AND reviewedAt < :to")
    suspend fun countBetween(from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM review_logs")
    suspend fun count(): Int

    @Insert
    suspend fun insert(log: ReviewLogEntity)

    @Insert
    suspend fun insertAll(logs: List<ReviewLogEntity>)

    @Query("SELECT * FROM review_logs ORDER BY reviewedAt")
    suspend fun getAll(): List<ReviewLogEntity>

    @Upsert
    suspend fun upsertAll(logs: List<ReviewLogEntity>)

    @Query("DELETE FROM review_logs")
    suspend fun deleteAll()
}
