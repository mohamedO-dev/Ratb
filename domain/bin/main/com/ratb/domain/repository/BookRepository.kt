package com.ratb.domain.repository

import com.ratb.core.model.Book
import com.ratb.domain.model.BookSummary
import kotlinx.coroutines.flow.Flow

interface BookRepository {
    fun observeBooks(): Flow<List<Book>>

    fun observeBookSummaries(): Flow<List<BookSummary>>

    fun observeBook(bookId: String): Flow<Book?>

    fun searchBooks(query: String): Flow<List<Book>>

    suspend fun getBook(bookId: String): Book?

    suspend fun upsertBook(book: Book)

    suspend fun deleteBook(bookId: String)

    suspend fun reorderBooks(orderedBookIds: List<String>)

    suspend fun nextBookSortOrder(): Int
}
