package com.sabbeh.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.sabbeh.data.local.entity.BookEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY sortOrder, createdAt")
    fun observeAll(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :bookId")
    fun observeById(bookId: String): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :bookId")
    suspend fun getById(bookId: String): BookEntity?

    @Query(
        """
        SELECT * FROM books
        WHERE title LIKE :pattern ESCAPE '\'
           OR IFNULL(author, '') LIKE :pattern ESCAPE '\'
           OR IFNULL(description, '') LIKE :pattern ESCAPE '\'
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

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM books")
    suspend fun nextSortOrder(): Int

    @Query("UPDATE books SET sortOrder = :sortOrder, updatedAt = :updatedAt WHERE id = :bookId")
    suspend fun updateSortOrder(bookId: String, sortOrder: Int, updatedAt: Long)
}
