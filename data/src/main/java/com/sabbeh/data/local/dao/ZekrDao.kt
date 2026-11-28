package com.sabbeh.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.sabbeh.data.local.entity.ZekrEntity
import kotlinx.coroutines.flow.Flow

@Dao
@Suppress("TooManyFunctions")
interface ZekrDao {
    @Query("SELECT * FROM azkar WHERE bookId = :bookId ORDER BY orderIndex, createdAt")
    fun observeForBook(bookId: String): Flow<List<ZekrEntity>>

    @Query("SELECT * FROM azkar WHERE id = :zekrId")
    fun observeById(zekrId: String): Flow<ZekrEntity?>

    @Query("SELECT * FROM azkar ORDER BY bookId, orderIndex")
    fun observeAll(): Flow<List<ZekrEntity>>

    @Query("SELECT * FROM azkar ORDER BY bookId, orderIndex")
    suspend fun getAll(): List<ZekrEntity>

    @Query("SELECT * FROM azkar WHERE bookId = :bookId ORDER BY orderIndex, createdAt")
    suspend fun getForBook(bookId: String): List<ZekrEntity>

    @Query("SELECT * FROM azkar WHERE id = :zekrId")
    suspend fun getById(zekrId: String): ZekrEntity?

    @Query("SELECT COUNT(*) FROM azkar")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM azkar")
    fun observeCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM azkar
        WHERE arabicTextNormalized LIKE :pattern ESCAPE '\'
           OR translationNormalized LIKE :pattern ESCAPE '\'
           OR categoryNormalized LIKE :pattern ESCAPE '\'
        ORDER BY bookId, orderIndex
        LIMIT 100
        """
    )
    fun search(pattern: String): Flow<List<ZekrEntity>>

    @Upsert
    suspend fun upsert(zekr: ZekrEntity)

    @Upsert
    suspend fun upsertAll(azkar: List<ZekrEntity>)

    @Query("DELETE FROM azkar WHERE id = :zekrId")
    suspend fun deleteById(zekrId: String)

    @Query("SELECT COALESCE(MAX(orderIndex), -1) + 1 FROM azkar WHERE bookId = :bookId")
    suspend fun nextOrderIndex(bookId: String): Int

    @Query("UPDATE azkar SET orderIndex = :orderIndex, updatedAt = :updatedAt WHERE id = :zekrId")
    suspend fun updateOrderIndex(zekrId: String, orderIndex: Int, updatedAt: Long)
}
