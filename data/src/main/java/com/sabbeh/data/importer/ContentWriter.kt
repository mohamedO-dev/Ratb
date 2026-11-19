package com.sabbeh.data.importer

import androidx.room.withTransaction
import com.sabbeh.core.arabic.ArabicNormalizer
import com.sabbeh.core.model.Book
import com.sabbeh.core.model.Zekr
import com.sabbeh.data.local.SabbehDatabase
import com.sabbeh.data.local.dao.BookDao
import com.sabbeh.data.local.dao.ZekrDao
import com.sabbeh.data.mapper.toEntity
import com.sabbeh.domain.common.Clock
import com.sabbeh.domain.common.IdGenerator
import com.sabbeh.domain.importer.ImportPreview
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContentWriter
@Inject
constructor(
    private val database: SabbehDatabase,
    private val bookDao: BookDao,
    private val zekrDao: ZekrDao,
    private val idGenerator: IdGenerator,
    private val clock: Clock
) {
    suspend fun insert(preview: ImportPreview, isBundled: Boolean, bundledKey: String?): String {
        val now = clock.now()
        val bookId = idGenerator.newId()
        val book = Book(
            id = bookId,
            title = preview.bookTitle,
            author = preview.author,
            description = preview.description,
            sourceNote = preview.sourceNote,
            isBundled = isBundled,
            bundledKey = bundledKey,
            contentVersion = if (isBundled) preview.contentVersion else 0,
            sortOrder = 0,
            createdAt = now,
            updatedAt = now
        )

        database.withTransaction {
            bookDao.upsert(
                book.copy(sortOrder = bookDao.nextSortOrder()).toEntity(
                    titleNormalized = ArabicNormalizer.normalizeForSearch(book.title),
                    authorNormalized = ArabicNormalizer.normalizeForSearch(book.author.orEmpty()),
                    descriptionNormalized =
                    ArabicNormalizer.normalizeForSearch(book.description.orEmpty())
                )
            )
            preview.azkar.forEachIndexed { index, imported ->
                val zekr = Zekr(
                    id = idGenerator.newId(),
                    bookId = bookId,
                    orderIndex = index,
                    arabicText = imported.arabicText,
                    translation = imported.translation,
                    explanation = imported.explanation,
                    sourceRef = imported.sourceRef,
                    repeatCount = imported.repeatCount,
                    category = imported.category,
                    sourceKey = imported.sourceKey,
                    createdAt = now,
                    updatedAt = now
                )
                zekrDao.upsert(
                    zekr.toEntity(
                        arabicTextNormalized =
                        ArabicNormalizer.normalizeForSearch(zekr.arabicText),
                        translationNormalized =
                        ArabicNormalizer.normalizeForSearch(zekr.translation.orEmpty()),
                        categoryNormalized =
                        ArabicNormalizer.normalizeForSearch(zekr.category.orEmpty())
                    )
                )
            }
        }
        return bookId
    }
}
