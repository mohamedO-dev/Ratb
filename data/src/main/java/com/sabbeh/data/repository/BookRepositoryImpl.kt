package com.sabbeh.data.repository

import androidx.room.withTransaction
import com.sabbeh.core.arabic.ArabicNormalizer
import com.sabbeh.core.model.Book
import com.sabbeh.data.local.SabbehDatabase
import com.sabbeh.data.local.dao.BookDao
import com.sabbeh.data.mapper.toDomain
import com.sabbeh.data.mapper.toEntity
import com.sabbeh.domain.common.Clock
import com.sabbeh.domain.model.BookSummary
import com.sabbeh.domain.repository.BookRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@Singleton
class BookRepositoryImpl
@Inject
constructor(
    private val bookDao: BookDao,
    private val database: SabbehDatabase,
    private val clock: Clock
) : BookRepository {
    override fun observeBooks(): Flow<List<Book>> =
        bookDao.observeAll().map { books -> books.map { it.toDomain() } }

    override fun observeBookSummaries(): Flow<List<BookSummary>> =
        bookDao.observeAllWithCount().map { rows ->
            rows.map { row -> BookSummary(book = row.book.toDomain(), zekrCount = row.zekrCount) }
        }

    override fun observeBook(bookId: String): Flow<Book?> =
        bookDao.observeById(bookId).map { it?.toDomain() }

    override fun searchBooks(query: String): Flow<List<Book>> {
        val normalized = ArabicNormalizer.normalizeForSearch(query)
        if (normalized.isBlank()) return flowOf(emptyList())
        return bookDao.search(ArabicNormalizer.toLikePattern(normalized))
            .map { books -> books.map { it.toDomain() } }
    }

    override suspend fun getBook(bookId: String): Book? = bookDao.getById(bookId)?.toDomain()

    override suspend fun upsertBook(book: Book) {
        val updated = book.copy(updatedAt = clock.now())
        bookDao.upsert(
            updated.toEntity(
                titleNormalized = ArabicNormalizer.normalizeForSearch(updated.title),
                authorNormalized = ArabicNormalizer.normalizeForSearch(updated.author.orEmpty()),
                descriptionNormalized =
                ArabicNormalizer.normalizeForSearch(updated.description.orEmpty())
            )
        )
    }

    override suspend fun deleteBook(bookId: String) {
        bookDao.deleteById(bookId)
    }

    override suspend fun reorderBooks(orderedBookIds: List<String>) {
        if (orderedBookIds.isEmpty()) return
        val now = clock.now().toEpochMilli()
        database.withTransaction {
            orderedBookIds.forEachIndexed { index, bookId ->
                bookDao.updateSortOrder(bookId, index, now)
            }
        }
    }

    override suspend fun nextBookSortOrder(): Int = bookDao.nextSortOrder()
}
