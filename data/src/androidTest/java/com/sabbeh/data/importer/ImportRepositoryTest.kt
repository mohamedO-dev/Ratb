package com.sabbeh.data.importer

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sabbeh.data.local.SabbehDatabase
import com.sabbeh.data.repository.BookRepositoryImpl
import com.sabbeh.data.repository.ZekrRepositoryImpl
import com.sabbeh.domain.common.Clock
import com.sabbeh.domain.common.IdGenerator
import com.sabbeh.domain.importer.ImportResult
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImportRepositoryTest {
    private lateinit var database: SabbehDatabase
    private lateinit var importRepository: ImportRepositoryImpl
    private lateinit var bookRepository: BookRepositoryImpl
    private lateinit var zekrRepository: ZekrRepositoryImpl

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            SabbehDatabase::class.java
        ).allowMainThreadQueries().build()

        var nextId = 0
        val ids = IdGenerator { "id-${nextId++}" }
        val clock = Clock { Instant.ofEpochMilli(1_000) }
        val writer = ContentWriter(
            database = database,
            bookDao = database.bookDao(),
            zekrDao = database.zekrDao(),
            idGenerator = ids,
            clock = clock
        )
        importRepository = ImportRepositoryImpl(ContentParser(), writer)
        bookRepository = BookRepositoryImpl(database.bookDao(), database, clock)
        zekrRepository = ZekrRepositoryImpl(database.zekrDao(), database, clock)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun importsJsonAndSearchesArabicWithoutTashkeel() = runTest {
        val preview = (
            importRepository.preview(
                fileName = "azkar.json",
                content = """
                    {
                      "book": {"title": "كتاب الاستيراد", "author": "مؤلف"},
                      "azkar": [
                        {
                          "arabicText": "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ",
                          "translation": "All praise is due to Allah",
                          "category": "تَسْبِيح",
                          "sourceRef": "مرجع"
                        }
                      ]
                    }
                """.trimIndent(),
                fallbackTitle = "Fallback"
            ) as ImportResult.Success
            ).preview

        val bookId = importRepository.import(preview)

        val books = bookRepository.observeBooks().first()
        val azkar = zekrRepository.observeZekrs(bookId).first()
        assertEquals("كتاب الاستيراد", books.single().title)
        assertEquals(1, azkar.size)
        assertEquals("الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ", azkar.single().arabicText)

        assertEquals(
            listOf(azkar.single().id),
            zekrRepository.searchZekrs("الحمد").first().map { it.id }
        )
        assertEquals(
            listOf(bookId),
            bookRepository.searchBooks("الاستيراد").first().map { it.id }
        )
        assertEquals(
            listOf(azkar.single().id),
            zekrRepository.searchZekrs("تسبيح").first().map { it.id }
        )
        assertEquals(
            listOf(azkar.single().id),
            zekrRepository.searchZekrs("praise").first().map { it.id }
        )
    }

    @Test
    fun importedBookAndAzkarAreNotBundled() = runTest {
        val preview = (
            importRepository.preview(
                fileName = "azkar.txt",
                content = "سُبْحَانَ اللَّهِ",
                fallbackTitle = "Fallback"
            ) as ImportResult.Success
            ).preview

        val bookId = importRepository.import(preview)

        val book = bookRepository.getBook(bookId)
        assertTrue(book != null && !book.isBundled && book.bundledKey == null)
        assertEquals(0, book?.contentVersion)
    }
}
