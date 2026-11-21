package com.sabbeh.core.arabic

import com.sabbeh.core.model.HideLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicConcealmentTest {
    private val words = listOf("الحمد", "لله", "رب", "العالمين")

    @Test
    fun `show all leaves every word visible`() {
        assertEquals(words, ArabicConcealment.concealWords(words, HideLevel.SHOW_ALL, "zekr-1"))
        assertEquals(
            "الحمد لله رب العالمين",
            ArabicConcealment.conceal("الحمد لله رب العالمين", HideLevel.SHOW_ALL, "zekr-1")
        )
    }

    @Test
    fun `hide all masks every word`() {
        assertEquals(
            List(words.size) { ArabicConcealment.MASK },
            ArabicConcealment.concealWords(words, HideLevel.HIDE_ALL, "zekr-1")
        )
    }

    @Test
    fun `first word hint keeps only the first word`() {
        assertEquals(
            listOf("الحمد", ArabicConcealment.MASK, ArabicConcealment.MASK, ArabicConcealment.MASK),
            ArabicConcealment.concealWords(words, HideLevel.FIRST_WORD_HINT, "zekr-1")
        )
        assertEquals(
            "الحمد …",
            ArabicConcealment.conceal("الحمد لله رب العالمين", HideLevel.FIRST_WORD_HINT, "zekr-1")
        )
    }

    @Test
    fun `random levels are deterministic for the same seed and level`() {
        val longWords = List(40) { index -> "كلمة$index" }

        HideLevel.entries
            .filter { it.name.startsWith("RANDOM_") }
            .forEach { level ->
                val first = ArabicConcealment.concealWords(longWords, level, "zekr-7")
                val second = ArabicConcealment.concealWords(longWords, level, "zekr-7")

                assertEquals(first, second)
                assertEquals(longWords.size, first.size)
                assertTrue(
                    first.zip(longWords).all { (shown, original) ->
                        shown == original || shown == ArabicConcealment.MASK
                    }
                )
            }
    }

    @Test
    fun `different seeds or levels change which words are masked`() {
        val longWords = List(40) { index -> "كلمة$index" }

        val seedA = ArabicConcealment.concealWords(longWords, HideLevel.RANDOM_50, "zekr-1")
        val seedB = ArabicConcealment.concealWords(longWords, HideLevel.RANDOM_50, "zekr-2")
        val level75 = ArabicConcealment.concealWords(longWords, HideLevel.RANDOM_75, "zekr-1")

        assertNotEquals(seedA, seedB)
        assertNotEquals(seedA, level75)
    }

    @Test
    fun `random levels always leave at least one word visible and one masked`() {
        val longWords = List(40) { index -> "كلمة$index" }

        HideLevel.entries
            .filter { it.name.startsWith("RANDOM_") }
            .forEach { level ->
                val concealed = ArabicConcealment.concealWords(longWords, level, "zekr-3")

                assertTrue(concealed.any { it == ArabicConcealment.MASK })
                assertTrue(concealed.any { it != ArabicConcealment.MASK })
            }
    }

    @Test
    fun `conceal splits and rejoins whitespace`() {
        assertEquals(
            "الحمد …",
            ArabicConcealment.conceal("  الحمد   لله  ", HideLevel.FIRST_WORD_HINT, "zekr-1")
        )
    }

    @Test
    fun `empty and blank text are returned unchanged`() {
        assertEquals("", ArabicConcealment.conceal("", HideLevel.HIDE_ALL, "zekr-1"))
        assertEquals("   ", ArabicConcealment.conceal("   ", HideLevel.HIDE_ALL, "zekr-1"))
        assertEquals(
            emptyList<String>(),
            ArabicConcealment.concealWords(emptyList(), HideLevel.HIDE_ALL, "x")
        )
        assertEquals(emptyList<String>(), ArabicConcealment.splitWords("   "))
    }

    @Test
    fun `split words collapses whitespace`() {
        assertEquals(
            listOf("الحمد", "لله", "رب"),
            ArabicConcealment.splitWords("  الحمد\tلله\n رب  ")
        )
    }
}
