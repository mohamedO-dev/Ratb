package com.sabbeh.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        SabbehDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun migrate1To2AddsNormalizedBookColumns() {
        helper.createDatabase(TEST_DB, 1).use { database ->
            database.execSQL(
                """
                INSERT INTO books (
                    id, title, author, description, language, sourceNote, coverColor,
                    coverIcon, isBundled, bundledKey, contentVersion, sortOrder,
                    createdAt, updatedAt
                ) VALUES (
                    'book-1', 'كتاب', 'مؤلف', NULL, 'ar', NULL, 1,
                    'book', 0, NULL, 0, 0, 1, 1
                )
                """.trimIndent()
            )
            database.execSQL(
                """
                INSERT INTO azkar (
                    id, bookId, orderIndex, arabicText, arabicTextNormalized,
                    translation, explanation, sourceRef, repeatCount, category,
                    audioUri, audioDisplayName, sourceKey, createdAt, updatedAt
                ) VALUES (
                    'zekr-1', 'book-1', 0, 'سبحان الله', 'سبحان الله',
                    'Glory be to Allah', NULL, NULL, 1, 'تسبيح',
                    NULL, NULL, NULL, 1, 1
                )
                """.trimIndent()
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB,
            2,
            true,
            MIGRATION_1_2
        )

        migrated.query(
            "SELECT titleNormalized, authorNormalized, descriptionNormalized FROM books WHERE id = 'book-1'"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("", cursor.getString(0))
            assertEquals("", cursor.getString(1))
            assertEquals("", cursor.getString(2))
        }
        migrated.query(
            "SELECT translationNormalized, categoryNormalized FROM azkar WHERE id = 'zekr-1'"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("", cursor.getString(0))
            assertEquals("", cursor.getString(1))
        }
        migrated.close()
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
