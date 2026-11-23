package com.sabbeh.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.sabbeh.data.local.entity.BookEntity
import kotlinx.coroutines.flow.Flow

@Suppress("TooManyFunctions")
@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY sortOrder, createdAt")
    fun observeAll(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books ORDER BY sortOrder, createdAt")
    suspend fun getAll(): List<BookEntity>

    @Query("DELETE FROM books")
    suspend fun deleteAll()

    @Query(
        """
        SELECT books.*, COUNT(azkar.id) AS zekrCount
        FROM books
        LEFT JOIN azkar ON azkar.bookId = books.id
        GROUP BY books.id
        ORDER BY books.sortOrder, books.createdAt
        """
    )
    fun observeAllWithCount(): Flow<List<BookWithZekrCount>>

    @Query("SELECT * FROM books WHERE id = :bookId")
    fun observeById(bookId: String): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :bookId")
    suspend fun getById(bookId: String): BookEntity?

    @Query("SELECT * FROM books WHERE bundledKey = :bundledKey LIMIT 1")
    suspend fun getByBundledKey(bundledKey: String): BookEntity?

    @Query(
        """
        SELECT * FROM books
        WHERE titleNormalized LIKE :pattern ESCAPE '\'
           OR authorNormalized LIKE :pattern ESCAPE '\'
           OR descriptionNormalized LIKE :pattern ESCAPE '\'
        ORDER BY sortOrder, createdAt
        LIMIT 100
        """
    )
    fun search(pattern: String): Flow<List<BookEntity>>

    @Upsert
    suspend fun upsert(book: BookEntity)

    @Upsert
    suspend fun upsertAll(books: List<BookEntity>)

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteById(bookId: String)

    @Query("SELECT COUNT(*) FROM books")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM books")
    suspend fun nextSortOrder(): Int

    @Query("UPDATE books SET sortOrder = :sortOrder, updatedAt = :updatedAt WHERE id = :bookId")
    suspend fun updateSortOrder(bookId: String, sortOrder: Int, updatedAt: Long)
}
