package com.sabbeh.domain.repository

import com.sabbeh.core.model.Book
import kotlinx.coroutines.flow.Flow

interface BookRepository {
    fun observeBooks(): Flow<List<Book>>

    fun observeBook(bookId: String): Flow<Book?>

    suspend fun getBook(bookId: String): Book?

    suspend fun upsertBook(book: Book)

    suspend fun deleteBook(bookId: String)

    suspend fun reorderBooks(orderedBookIds: List<String>)
}
