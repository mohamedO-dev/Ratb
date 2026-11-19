package com.sabbeh.domain.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsCacheKeyTest {
    @Test
    fun `key is stable for the same text and voice`() {
        val first = TtsCacheKey.of("سُبْحَانَ اللَّهِ", "ar-voice")
        val second = TtsCacheKey.of("  سُبْحَانَ اللَّهِ  ", "ar-voice")

        assertEquals(first, second)
        assertEquals(64, first.length)
        assertTrue(first.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun `different text produces a different key`() {
        assertNotEquals(
            TtsCacheKey.of("ذكر أول", "ar-voice"),
            TtsCacheKey.of("ذكر ثانٍ", "ar-voice")
        )
    }

    @Test
    fun `different voice produces a different key`() {
        assertNotEquals(
            TtsCacheKey.of("ذكر", "ar-voice-1"),
            TtsCacheKey.of("ذكر", "ar-voice-2")
        )
    }

    @Test
    fun `different locale produces a different key`() {
        assertNotEquals(
            TtsCacheKey.of("ذكر", "voice", "ar"),
            TtsCacheKey.of("ذكر", "voice", "en")
        )
    }

    @Test
    fun `file name has wav extension`() {
        assertTrue(
            TtsCacheKey.fileName("ذكر", "ar-voice").endsWith(".wav")
        )
    }
}
