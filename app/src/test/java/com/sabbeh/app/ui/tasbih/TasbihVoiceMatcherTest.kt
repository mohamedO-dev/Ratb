package com.sabbeh.app.ui.tasbih

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TasbihVoiceMatcherTest {
    private val phrases = listOf(
        "سبحان الله",
        "الحمد لله",
        "الله أكبر",
        "لا إله إلا الله",
        "أستغفر الله",
        "سبحان الله وبحمده"
    )

    @Test
    fun `each known phrase selects its own index`() {
        val matcher = TasbihVoiceMatcher(phrases)

        phrases.forEachIndexed { index, phrase ->
            val match = checkNotNull(matcher.match(phrase))
            assertTrue(match.passed)
            assertEquals(index, match.phraseIndex)
            assertEquals(1, match.count)
        }
    }

    @Test
    fun `repeated short phrase counts every repetition`() {
        val match = checkNotNull(
            TasbihVoiceMatcher(phrases).match("سبحان الله سبحان الله سبحان الله")
        )

        assertTrue(match.passed)
        assertEquals(0, match.phraseIndex)
        assertEquals(3, match.count)
    }

    @Test
    fun `repeated longer phrase wins over its short prefix`() {
        val match = checkNotNull(
            TasbihVoiceMatcher(phrases)
                .match("سبحان الله وبحمده سبحان الله وبحمده سبحان الله وبحمده")
        )

        assertTrue(match.passed)
        assertEquals(5, match.phraseIndex)
        assertEquals(3, match.count)
    }

    @Test
    fun `an incomplete trailing repetition is not counted`() {
        val match = checkNotNull(
            TasbihVoiceMatcher(phrases).match("سبحان الله سبحان الله سبحان")
        )

        assertTrue(match.passed)
        assertEquals(0, match.phraseIndex)
        assertEquals(2, match.count)
    }

    @Test
    fun `a partial transcript counts only complete phrases`() {
        val match = checkNotNull(TasbihVoiceMatcher(phrases).match("سبحان الله سبحان"))

        assertTrue(match.passed)
        assertEquals(1, match.count)
    }

    @Test
    fun `a filler word inside one phrase still counts once`() {
        val match = checkNotNull(TasbihVoiceMatcher(phrases).match("سبحان يا الله"))

        assertTrue(match.passed)
        assertEquals(0, match.phraseIndex)
        assertEquals(1, match.count)
    }

    @Test
    fun `a dropped word still counts the repetition`() {
        val match = checkNotNull(TasbihVoiceMatcher(phrases).match("لا إله الله"))

        assertTrue(match.passed)
        assertEquals(3, match.phraseIndex)
        assertEquals(1, match.count)
    }

    @Test
    fun `one missing word in a short phrase still counts`() {
        val match = checkNotNull(TasbihVoiceMatcher(listOf("لا حول ولا")).match("لا حول"))

        assertTrue(match.passed)
        assertEquals(0, match.phraseIndex)
        assertEquals(1, match.count)
    }

    @Test
    fun `an added word still counts the repetition`() {
        val match = checkNotNull(TasbihVoiceMatcher(phrases).match("الله يا أكبر"))

        assertTrue(match.passed)
        assertEquals(2, match.phraseIndex)
        assertEquals(1, match.count)
    }

    @Test
    fun `added words do not break repeated counting`() {
        val match = checkNotNull(
            TasbihVoiceMatcher(phrases).match("الله يا أكبر الله يا أكبر")
        )

        assertTrue(match.passed)
        assertEquals(2, match.phraseIndex)
        assertEquals(2, match.count)
    }

    @Test
    fun `longer phrase wins over its prefix`() {
        val matcher = TasbihVoiceMatcher(phrases)

        val full = checkNotNull(matcher.match("سبحان الله وبحمده"))
        val short = checkNotNull(matcher.match("سبحان الله"))

        assertEquals(5, full.phraseIndex)
        assertEquals(0, short.phraseIndex)
    }

    @Test
    fun `tashkeel and hamza variants are ignored`() {
        val matcher = TasbihVoiceMatcher(phrases)

        val subhan = checkNotNull(matcher.match("سُبْحَانَ اللَّهِ"))
        val tawhid = checkNotNull(matcher.match("لا اله الا الله"))

        assertEquals(0, subhan.phraseIndex)
        assertEquals(3, tawhid.phraseIndex)
    }

    @Test
    fun `unrelated speech does not pass`() {
        val match = checkNotNull(TasbihVoiceMatcher(phrases).match("اللهم صل على محمد"))

        assertFalse(match.passed)
    }

    @Test
    fun `blank transcripts have no match`() {
        assertNull(TasbihVoiceMatcher(phrases).match("   "))
        assertNull(TasbihVoiceMatcher(emptyList()).match("سبحان الله"))
    }
}
