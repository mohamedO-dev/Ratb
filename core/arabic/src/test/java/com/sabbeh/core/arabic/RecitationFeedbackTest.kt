package com.sabbeh.core.arabic

import org.junit.Assert.assertEquals
import org.junit.Test

class RecitationFeedbackTest {
    private val matcher = ArabicTextMatcher()

    @Test
    fun `an exact recitation marks every expected word as matched`() {
        val match = matcher.match(
            expectedText = "الحَمْدُ لِلَّهِ رَبِّ العَالَمِينَ",
            transcriptText = "الحمد لله رب العالمين"
        )

        val expected = RecitationFeedback.expectedWords(match)
        val transcript = RecitationFeedback.transcriptWords(match)

        assertEquals(4, expected.size)
        assertEquals(listOf(0, 1, 2, 3), expected.map { it.sourceIndex })
        assertEquals(
            listOf("الحَمْدُ", "لِلَّهِ", "رَبِّ", "العَالَمِينَ"),
            expected.map { it.text }
        )
        assertEquals(
            List(4) { WordStatus.MATCHED },
            expected.map { it.status }
        )
        assertEquals(List(4) { WordStatus.MATCHED }, transcript.map { it.status })
        assertEquals(List(4) { 1.0 }, expected.map { it.similarity })
    }

    @Test
    fun `a missing word is marked as missed`() {
        val match = matcher.match(
            expectedText = "الحمد لله رب العالمين",
            transcriptText = "الحمد لله"
        )

        val expected = RecitationFeedback.expectedWords(match)
        val transcript = RecitationFeedback.transcriptWords(match)

        assertEquals(4, expected.size)
        assertEquals(
            listOf(WordStatus.MATCHED, WordStatus.MATCHED, WordStatus.MISSED, WordStatus.MISSED),
            expected.map { it.status }
        )
        assertEquals(2, transcript.size)
        assertEquals(List(2) { WordStatus.MATCHED }, transcript.map { it.status })
    }

    @Test
    fun `a substituted word is missed on one side and extra on the other`() {
        val match = matcher.match(
            expectedText = "الحمد لله",
            transcriptText = "الحمد كتاب"
        )

        val expected = RecitationFeedback.expectedWords(match)
        val transcript = RecitationFeedback.transcriptWords(match)

        assertEquals(listOf(WordStatus.MATCHED, WordStatus.MISSED), expected.map { it.status })
        assertEquals(listOf(WordStatus.MATCHED, WordStatus.EXTRA), transcript.map { it.status })
        assertEquals("كتاب", transcript.last().text)
    }

    @Test
    fun `a near match keeps both sides marked as near`() {
        val match = matcher.match(
            expectedText = "الرحمن الرحيم",
            transcriptText = "الرحمن الرحمن"
        )

        val expected = RecitationFeedback.expectedWords(match)
        val transcript = RecitationFeedback.transcriptWords(match)

        assertEquals(WordStatus.NEAR_MATCH, expected.last().status)
        assertEquals(WordStatus.NEAR_MATCH, transcript.last().status)
        assertEquals(expected.last().similarity, transcript.last().similarity, 0.0)
    }

    @Test
    fun `an expanded source word is grouped into one display word`() {
        val match = matcher.match(
            expectedText = "ﷺ",
            transcriptText = "صلى الله عليه وسلم"
        )

        val expected = RecitationFeedback.expectedWords(match)

        assertEquals(1, expected.size)
        assertEquals(0, expected.single().sourceIndex)
        assertEquals("صلي الله عليه وسلم", expected.single().text)
        assertEquals(WordStatus.MATCHED, expected.single().status)
        assertEquals(4, match.expectedCount)
    }

    @Test
    fun `the worst status wins when a source word expands`() {
        val match = matcher.match(
            expectedText = "ﷺ",
            transcriptText = "صلى الله عليه"
        )

        val expected = RecitationFeedback.expectedWords(match)

        assertEquals(1, expected.size)
        assertEquals(WordStatus.MISSED, expected.single().status)
        assertEquals(0.0, expected.single().similarity, 0.0)
    }

    @Test
    fun `display words keep source order and omit standalone punctuation`() {
        assertEquals(
            listOf("لا،", "إله", "إلا", "الله!"),
            RecitationFeedback.displayWords("لا، إله -- إلا الله!")
        )
        assertEquals(
            listOf("الله", "أكبر"),
            RecitationFeedback.displayWords("الله -- أكبر")
        )
        assertEquals(emptyList<String>(), RecitationFeedback.displayWords(" -- "))
    }

    @Test
    fun `display words expand ligatures into one display word`() {
        assertEquals(
            listOf("صلي الله عليه وسلم"),
            RecitationFeedback.displayWords("ﷺ")
        )
    }

    @Test
    fun `an empty transcript produces no transcript feedback`() {
        val match = matcher.match("الحمد لله", "")

        assertEquals(2, RecitationFeedback.expectedWords(match).size)
        assertEquals(emptyList<FeedbackWord>(), RecitationFeedback.transcriptWords(match))
    }
}
