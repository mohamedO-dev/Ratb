package com.ratb.app.ui.tasbih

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
        "سبحان الله وبحمده",
        "لا إله إلا الله وحده لا شريك له له الملك وله الحمد"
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
    fun `short prefix inside a longer phrase is not counted`() {
        val match = checkNotNull(TasbihVoiceMatcher(phrases).match("سبحان الله وبحمده"))

        assertEquals(5, match.phraseIndex)
        assertEquals(1, match.count)
    }

    @Test
    fun `a live partial of the longer phrase does not count the short prefix`() {
        val matcher = TasbihVoiceMatcher(phrases)

        val partial = checkNotNull(matcher.match("سبحان الله", holdIncompletePrefix = true))
        assertFalse(partial.passed)
        assertEquals(0, partial.count)

        val complete = checkNotNull(matcher.match("سبحان الله وبحمده"))
        assertTrue(complete.passed)
        assertEquals(5, complete.phraseIndex)
        assertEquals(1, complete.count)
    }

    @Test
    fun `holding keeps earlier repetitions of the short phrase`() {
        val match = checkNotNull(
            TasbihVoiceMatcher(phrases)
                .match("سبحان الله سبحان الله", holdIncompletePrefix = true)
        )

        assertTrue(match.passed)
        assertEquals(0, match.phraseIndex)
        assertEquals(1, match.count)
    }

    @Test
    fun `the short tahlil is not counted as the long tahlil`() {
        val match = checkNotNull(TasbihVoiceMatcher(phrases).match("لا إله إلا الله"))

        assertTrue(match.passed)
        assertEquals(3, match.phraseIndex)
        assertEquals(1, match.count)
    }

    @Test
    fun `the long tahlil counts on its own`() {
        val match = checkNotNull(
            TasbihVoiceMatcher(phrases)
                .match("لا إله إلا الله وحده لا شريك له له الملك وله الحمد")
        )

        assertTrue(match.passed)
        assertEquals(6, match.phraseIndex)
        assertEquals(1, match.count)
    }

    @Test
    fun `the hamdalah inside the long tahlil is not a short repetition`() {
        val match = checkNotNull(
            TasbihVoiceMatcher(phrases).match("له الملك وله الحمد")
        )

        assertFalse(match.passed)
        assertEquals(0, match.count)
    }

    @Test
    fun `an unfinished long tahlil does not count the short tahlil`() {
        val matcher = TasbihVoiceMatcher(phrases)
        val partial = checkNotNull(
            matcher.match("لا إله إلا الله وحده لا شريك له له", holdIncompletePrefix = true)
        )
        val final = checkNotNull(
            matcher.match("لا إله إلا الله وحده لا شريك له له")
        )

        assertFalse(partial.passed)
        assertEquals(0, partial.count)
        assertFalse(final.passed)
        assertEquals(0, final.count)
    }

    @Test
    fun `repeated long tahlil counts every repetition`() {
        val tahlil = "لا إله إلا الله وحده لا شريك له له الملك وله الحمد"
        val match = checkNotNull(TasbihVoiceMatcher(phrases).match("$tahlil $tahlil"))

        assertTrue(match.passed)
        assertEquals(6, match.phraseIndex)
        assertEquals(2, match.count)
    }

    @Test
    fun `holding does not delay a phrase that is nobody's prefix`() {
        val match = checkNotNull(
            TasbihVoiceMatcher(phrases).match("الحمد لله", holdIncompletePrefix = true)
        )

        assertTrue(match.passed)
        assertEquals(1, match.phraseIndex)
        assertEquals(1, match.count)
    }

    @Test
    fun `matchAll reports every recited phrase newest first`() {
        val matches = TasbihVoiceMatcher(phrases)
            .matchAll("سبحان الله سبحان الله الحمد لله")

        assertEquals(listOf(1, 0), matches.map { it.phraseIndex })
        assertEquals(1, matches[0].count)
        assertEquals(2, matches[1].count)
    }

    @Test
    fun `matchAll keeps a repetition that no longer ends the transcript`() {
        val matches = TasbihVoiceMatcher(phrases)
            .matchAll("سبحان الله الحمد لله", holdIncompletePrefix = true)

        assertEquals(listOf(1, 0), matches.map { it.phraseIndex })
        assertEquals(1, matches[1].count)
    }

    @Test
    fun `matchAll omits a held trailing prefix`() {
        val matches = TasbihVoiceMatcher(phrases)
            .matchAll("سبحان الله", holdIncompletePrefix = true)

        assertTrue(matches.isEmpty())
    }

    @Test
    fun `matchAll counts earlier repetitions of a held prefix`() {
        val matches = TasbihVoiceMatcher(phrases)
            .matchAll("سبحان الله سبحان الله", holdIncompletePrefix = true)

        assertEquals(1, matches.size)
        assertEquals(0, matches[0].phraseIndex)
        assertEquals(1, matches[0].count)
    }

    @Test
    fun `matchAll reports the long phrase without counting its short prefix`() {
        val matches = TasbihVoiceMatcher(phrases).matchAll("سبحان الله وبحمده")

        assertEquals(1, matches.size)
        assertEquals(5, matches[0].phraseIndex)
        assertEquals(1, matches[0].count)
    }

    @Test
    fun `matchAll reports both sides of a dhikr change in one utterance`() {
        val matches = TasbihVoiceMatcher(phrases)
            .matchAll("لا إله إلا الله سبحان الله وبحمده")

        assertEquals(listOf(5, 3), matches.map { it.phraseIndex })
        assertEquals(1, matches[0].count)
        assertEquals(1, matches[1].count)
    }

    @Test
    fun `matchAll does not count a short dhikr nested inside a longer one`() {
        val nested = "لا حول ولا قوة إلا بالله الحمد لله"
        val matches = TasbihVoiceMatcher(listOf("الحمد لله", nested)).matchAll(nested)

        assertEquals(1, matches.size)
        assertEquals(1, matches[0].phraseIndex)
        assertEquals(1, matches[0].count)
    }

    @Test
    fun `a continuation points at the longer phrase that extends the prefix`() {
        val matcher = TasbihVoiceMatcher(phrases)

        assertEquals(5, matcher.continuationOf(0, "وبحمده"))
        assertEquals(5, matcher.continuationOf(0, "و بحمده"))
        assertEquals(6, matcher.continuationOf(3, "وحده لا شريك له له الملك وله الحمد"))
    }

    @Test
    fun `a full phrase or unrelated speech is not a continuation`() {
        val matcher = TasbihVoiceMatcher(phrases)

        assertNull(matcher.continuationOf(0, "سبحان الله وبحمده"))
        assertNull(matcher.continuationOf(0, "سبحان الله"))
        assertNull(matcher.continuationOf(0, "الحمد لله"))
    }

    @Test
    fun `continuation detection works for any prefix pair`() {
        val custom = listOf("يا الله", "يا الله يا رحيم")

        assertEquals(1, TasbihVoiceMatcher(custom).continuationOf(0, "يا رحيم"))
    }

    @Test
    fun `a split conjunction in the suffix still continues`() {
        val custom = listOf("يا الله", "يا الله و رحيم")
        val matcher = TasbihVoiceMatcher(custom)

        assertEquals(1, matcher.continuationOf(0, "ورحيم"))
        assertEquals(1, matcher.continuationOf(0, "و رحيم"))
    }

    @Test
    fun `matchAll marks a trailing phrase that can still grow`() {
        val match = TasbihVoiceMatcher(phrases).matchAll("سبحان الله").single()

        assertTrue(match.endsTranscript)
        assertTrue(match.canExtend)
    }

    @Test
    fun `a split conjunction is re-joined for matching`() {
        val matcher = TasbihVoiceMatcher(phrases)

        assertEquals("وبحمده", matcher.joinConjunctions("و بحمده"))

        val matches = matcher.matchAll("سبحان الله " + matcher.joinConjunctions("و بحمده"))
        assertEquals(listOf(5), matches.map { it.phraseIndex })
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
