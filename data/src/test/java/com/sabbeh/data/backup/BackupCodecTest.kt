package com.sabbeh.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupCodecTest {
    @Test
    fun `round trips a backup file`() {
        val file = BackupFile(
            exportedAtEpochMillis = 1_000,
            books = listOf(
                BackupBook(id = "book", title = "حصن المسلم", createdAt = 1, updatedAt = 2)
            ),
            azkar = listOf(
                BackupZekr(
                    id = "zekr",
                    bookId = "book",
                    orderIndex = 0,
                    arabicText = "سبحان الله",
                    createdAt = 1,
                    updatedAt = 2
                )
            )
        )

        val decoded = BackupCodec.decode(BackupCodec.encode(file))

        assertEquals(file, decoded)
    }

    @Test
    fun `rejects an unsupported version`() {
        val json = """{"formatVersion": 99, "books": []}"""

        assertThrows(BackupFormatException::class.java) { BackupCodec.decode(json) }
    }

    @Test
    fun `rejects malformed json`() {
        assertThrows(BackupFormatException::class.java) {
            BackupCodec.decode("{not json")
        }
    }
}
