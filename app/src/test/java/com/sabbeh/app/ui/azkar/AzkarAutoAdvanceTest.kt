package com.sabbeh.app.ui.azkar

import com.sabbeh.core.model.Zekr
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class AzkarAutoAdvanceTest {
    private val now = Instant.parse("2026-11-29T10:00:00Z")

    @Test
    fun `advances to the following zekr`() {
        val zekrs = listOf(zekr("z1"), zekr("z2"))

        assertEquals(1, nextIncompleteZekrIndex(zekrs, counts = emptyMap(), fromId = "z1"))
    }

    @Test
    fun `skips zekrs that already reached their target`() {
        val zekrs = listOf(zekr("z1"), zekr("z2"), zekr("z3", repeatCount = 2))

        assertEquals(
            2,
            nextIncompleteZekrIndex(zekrs, counts = mapOf("z2" to 1), fromId = "z1")
        )
    }

    @Test
    fun `stays put when every following zekr is complete`() {
        val zekrs = listOf(zekr("z1"), zekr("z2"))

        assertEquals(
            -1,
            nextIncompleteZekrIndex(zekrs, counts = mapOf("z2" to 1), fromId = "z1")
        )
    }

    @Test
    fun `unknown zekr does not move the list`() {
        val zekrs = listOf(zekr("z1"), zekr("z2"))

        assertEquals(-1, nextIncompleteZekrIndex(zekrs, counts = emptyMap(), fromId = "missing"))
    }

    private fun zekr(id: String, repeatCount: Int = 1): Zekr = Zekr(
        id = id,
        bookId = "book",
        orderIndex = id.last().code,
        arabicText = "ذكر",
        repeatCount = repeatCount,
        createdAt = now,
        updatedAt = now
    )
}
