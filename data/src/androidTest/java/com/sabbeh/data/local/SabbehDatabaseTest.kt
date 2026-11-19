package com.sabbeh.data.local

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sabbeh.data.local.entity.BookEntity
import com.sabbeh.data.local.entity.DailyStatsEntity
import com.sabbeh.data.local.entity.ReviewLogEntity
import com.sabbeh.data.local.entity.ZekrEntity
import com.sabbeh.data.local.entity.ZekrProgressEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SabbehDatabaseTest {
    private lateinit var database: SabbehDatabase

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    SabbehDatabase::class.java
                ).allowMainThreadQueries()
                .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun bookAndZekrRoundTripAndOrdering() = runTest {
        database.bookDao().upsert(book())
        database.zekrDao().upsert(zekr(id = "second", orderIndex = 2))
        database.zekrDao().upsert(zekr(id = "first", orderIndex = 1))

        val azkar = database.zekrDao().observeForBook("book-1").first()

        assertEquals(listOf("first", "second"), azkar.map { it.id })
        assertEquals("الحمد لله", azkar.first().arabicTextNormalized)
    }

    @Test
    fun searchFindsNormalizedArabicText() = runTest {
        database.bookDao().upsert(book())
        database.zekrDao().upsert(zekr(id = "hamd", normalized = "الحمد لله رب العالمين"))
        database.zekrDao().upsert(zekr(id = "tasbih", normalized = "سبحان الله وبحمده"))

        val results = database.zekrDao().search("%الحمد%").first()

        assertEquals(listOf("hamd"), results.map { it.id })
    }

    @Test
    fun deletingBookCascadesToZekrProgressAndReviewLogs() = runTest {
        database.bookDao().upsert(book())
        database.zekrDao().upsert(zekr())
        database.progressDao().upsert(progress())
        database.reviewLogDao().insert(reviewLog())

        database.bookDao().deleteById("book-1")

        assertEquals(0, database.zekrDao().count())
        assertEquals(0, database.progressDao().count())
        assertEquals(0, database.reviewLogDao().count())
    }

    @Test
    fun deletingZekrCascadesToProgressAndReviewLogs() = runTest {
        database.bookDao().upsert(book())
        database.zekrDao().upsert(zekr())
        database.progressDao().upsert(progress())
        database.reviewLogDao().insert(reviewLog())

        database.zekrDao().deleteById("zekr-1")

        assertEquals(0, database.progressDao().count())
        assertEquals(0, database.reviewLogDao().count())
        assertNull(database.zekrDao().getById("zekr-1"))
    }

    @Test
    fun foreignKeyRejectsOrphanZekr() {
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { database.zekrDao().upsert(zekr(bookId = "missing-book")) }
        }
    }

    @Test
    fun dueProgressExcludesFutureItems() = runTest {
        database.bookDao().upsert(book())
        database.zekrDao().upsert(zekr(id = "due"))
        database.zekrDao().upsert(zekr(id = "future", orderIndex = 1))
        database.progressDao().upsert(progress(zekrId = "due", dueAt = 100))
        database.progressDao().upsert(progress(zekrId = "future", dueAt = 900))

        val due = database.progressDao().observeDue(now = 500).first()

        assertEquals(listOf("due"), due.map { it.zekrId })
        assertEquals(1, database.progressDao().observeDueCount(now = 500).first())
    }

    @Test
    fun dailyStatsRoundTrip() = runTest {
        val stats =
            DailyStatsEntity(
                studyDate = 20_000,
                newCount = 3,
                reviewCount = 7,
                minutes = 12,
                avgScore = 91.5,
                sessions = 2,
                updatedAt = 123
            )
        database.dailyStatsDao().upsert(stats)

        val loaded = database.dailyStatsDao().getByDate(20_000)

        assertNotNull(loaded)
        assertEquals(stats, loaded)
    }

    private fun book(id: String = "book-1") = BookEntity(
        id = id,
        title = "اختبار",
        createdAt = 1,
        updatedAt = 1
    )

    private fun zekr(
        id: String = "zekr-1",
        bookId: String = "book-1",
        orderIndex: Int = 0,
        normalized: String = "الحمد لله"
    ) = ZekrEntity(
        id = id,
        bookId = bookId,
        orderIndex = orderIndex,
        arabicText = "الحمد لله",
        arabicTextNormalized = normalized,
        createdAt = 1,
        updatedAt = 1
    )

    private fun progress(zekrId: String = "zekr-1", dueAt: Long = 100) = ZekrProgressEntity(
        zekrId = zekrId,
        dueAt = dueAt,
        createdAt = 1,
        updatedAt = 1
    )

    private fun reviewLog() = ReviewLogEntity(
        id = "review-1",
        zekrId = "zekr-1",
        reviewedAt = 50,
        mode = "READ",
        stateBefore = "NEW",
        stateAfter = "LEARNING"
    )
}
