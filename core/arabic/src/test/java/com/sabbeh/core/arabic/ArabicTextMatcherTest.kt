package com.sabbeh.core.arabic

import com.sabbeh.core.model.RecallGrade
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicTextMatcherTest {
    private val matcher = ArabicTextMatcher()

    @Test
    fun exactTextWithTashkeelAndPunctuationScoresFull() {
        val result = matcher.match(
            expectedText = "الحَمْدُ لِلَّهِ رَبِّ العَالَمِينَ",
            transcriptText = "الحمد لله رب العالمين"
        )

        assertEquals(4, result.expectedCount)
        assertEquals(4, result.transcriptCount)
        assertEquals(4, result.matchedCount)
        assertEquals(0, result.nearMatchCount)
        assertEquals(0, result.missedCount)
        assertEquals(0, result.extraCount)
        assertEquals(100, result.score)
        assertTrue(result.passed)
        assertEquals(RecallGrade.EASY, result.grade)
        assertTrue(result.alignment.all { word -> word.status == WordStatus.MATCHED })
    }

    @Test
    fun normalizesArabicVariantsTatweelAndDigits() {
        val result = matcher.match(
            expectedText = "الأحزاب مسجدة مؤمن مصطفى بِسْـــمِ ١٠٠",
            transcriptText = "الاحزاب مسجده مومن مصطفي بسم 100"
        )

        assertEquals(100, result.score)
        assertTrue(result.passed)
    }

    @Test
    fun ignoresPunctuationAndExtraWhitespace() {
        val result = matcher.match(
            expectedText = "لا، إله -- إلا الله!",
            transcriptText = "  لا اله الا الله  "
        )

        assertEquals(4, result.expectedCount)
        assertEquals(4, result.transcriptCount)
        assertEquals(100, result.score)
    }

    @Test
    fun nearMatchGetsPartialCreditButNotAFullScore() {
        val result = matcher.match(
            expectedText = "الرحمن الرحيم",
            transcriptText = "الرحمن الرحمن"
        )

        assertEquals(1, result.matchedCount)
        assertEquals(1, result.nearMatchCount)
        assertEquals(0, result.missedCount)
        assertEquals(85, result.score)
        assertTrue(result.passed)
        assertEquals(RecallGrade.GOOD, result.grade)
        assertEquals(WordStatus.NEAR_MATCH, result.alignment.last().status)
    }

    @Test
    fun missingWordsLowerTheScore() {
        val result = matcher.match(
            expectedText = "الحمد لله رب العالمين",
            transcriptText = "الحمد لله"
        )

        assertEquals(2, result.matchedCount)
        assertEquals(0, result.nearMatchCount)
        assertEquals(2, result.missedCount)
        assertEquals(0, result.extraCount)
        assertEquals(50, result.score)
        assertFalse(result.passed)
        assertEquals(RecallGrade.AGAIN, result.grade)
    }

    @Test
    fun extraWordsArePenalizedAndCapped() {
        val result = matcher.match(
            expectedText = "الله",
            transcriptText = "الله واحد اثنان ثلاثة أربعة خمسة ستة"
        )

        assertEquals(1, result.matchedCount)
        assertEquals(6, result.extraCount)
        assertEquals(90, result.score)
        assertTrue(result.passed)
        assertEquals(RecallGrade.GOOD, result.grade)
    }

    @Test
    fun lowSimilaritySubstitutionIsMissedAndExtra() {
        val result = matcher.match(
            expectedText = "الحمد لله",
            transcriptText = "الحمد كتاب"
        )

        assertEquals(1, result.matchedCount)
        assertEquals(1, result.missedCount)
        assertEquals(1, result.extraCount)
        assertEquals(48, result.score)
        assertFalse(result.passed)
        assertEquals(RecallGrade.AGAIN, result.grade)
        val lastStep = result.alignment.filter { word -> word.alignmentIndex == 1 }
        assertEquals(2, lastStep.size)
        assertEquals(WordStatus.MISSED, lastStep[0].status)
        assertEquals(WordStatus.EXTRA, lastStep[1].status)
    }

    @Test
    fun emptyTranscriptScoresZeroButKeepsExpectedWords() {
        val result = matcher.match(
            expectedText = "الحمد لله",
            transcriptText = ""
        )

        assertEquals(2, result.expectedCount)
        assertEquals(0, result.transcriptCount)
        assertEquals(2, result.missedCount)
        assertEquals(0, result.score)
        assertFalse(result.passed)
        assertEquals(RecallGrade.AGAIN, result.grade)
    }

    @Test
    fun emptyExpectedTextScoresZero() {
        val result = matcher.match(
            expectedText = " ",
            transcriptText = "الله"
        )

        assertEquals(0, result.expectedCount)
        assertEquals(1, result.transcriptCount)
        assertEquals(1, result.extraCount)
        assertEquals(0, result.score)
        assertFalse(result.passed)
        assertEquals(RecallGrade.AGAIN, result.grade)
        assertEquals(WordStatus.EXTRA, result.alignment.single().status)
    }

    @Test
    fun emptyExpectedAndTranscriptScoreZero() {
        val result = matcher.match(expectedText = "", transcriptText = "")

        assertEquals(0, result.expectedCount)
        assertEquals(0, result.transcriptCount)
        assertEquals(0, result.alignment.size)
        assertEquals(0, result.score)
        assertFalse(result.passed)
    }

    @Test
    fun partialRecitationDoesNotPass() {
        val result = matcher.match(
            expectedText = "الحمد لله رب العالمين",
            transcriptText = "الحمد لله رب"
        )

        assertEquals(3, result.matchedCount)
        assertEquals(1, result.missedCount)
        assertEquals(75, result.score)
        assertFalse(result.passed)
        assertEquals(RecallGrade.HARD, result.grade)
    }

    @Test
    fun reorderedWordsAreNotTreatedAsAMatch() {
        val result = matcher.match(
            expectedText = "الله أكبر",
            transcriptText = "أكبر الله"
        )

        assertEquals(0, result.matchedCount)
        assertEquals(2, result.missedCount)
        assertEquals(2, result.extraCount)
        assertEquals(0, result.score)
        assertFalse(result.passed)
    }

    @Test
    fun repeatedWordsAreAlignedDeterministically() {
        val first = matcher.match("لا لا لا", "لا لا")
        val second = matcher.match("لا لا لا", "لا لا")

        assertEquals(first, second)
        assertEquals(2, first.matchedCount)
        assertEquals(1, first.missedCount)
        assertEquals(67, first.score)
    }

    @Test
    fun longZekrCanBeMatched() {
        val text = List(300) { "الله" }.joinToString(" ")
        val result = matcher.match(text, text)

        assertEquals(300, result.matchedCount)
        assertEquals(100, result.score)
        assertTrue(result.passed)
    }

    @Test
    fun scoreCanBeGoodButBelowTheStricterPassThreshold() {
        val expected = List(100) { "الله" }.joinToString(" ")
        val transcript = List(82) { "الله" }.joinToString(" ")
        val result = matcher.match(expected, transcript)

        assertEquals(82, result.score)
        assertEquals(RecallGrade.GOOD, result.grade)
        assertFalse(result.passed)
    }

    @Test
    fun passThresholdAndMatchThresholdAreConfigurable() {
        val lenient = ArabicTextMatcher(
            MatcherConfig(
                passThreshold = 70,
                matchThreshold = 0.60
            )
        ).match("الرحمن", "الرحيم")

        assertEquals(100, lenient.score)
        assertTrue(lenient.passed)
        assertEquals(RecallGrade.EASY, lenient.grade)
    }

    @Test
    fun normalizationOptionsFlowThroughTheMatcher() {
        assertEquals(100, matcher.match("رحمة", "رحمه").score)
        assertEquals(70, matcher.match("شيء", "شي").score)

        val preserveTaMarbuta = ArabicTextMatcher(
            MatcherConfig(
                normalization = ArabicNormalizationOptions(unifyTaMarbuta = false)
            )
        ).match("رحمة", "رحمه")
        assertEquals(70, preserveTaMarbuta.score)
        assertEquals(WordStatus.NEAR_MATCH, preserveTaMarbuta.alignment.single().status)

        val removeHamza = ArabicTextMatcher(
            MatcherConfig(
                normalization = ArabicNormalizationOptions(removeStandaloneHamza = true)
            )
        ).match("شيء", "شي")
        assertEquals(100, removeHamza.score)
        assertTrue(removeHamza.passed)
    }

    @Test
    fun customGradeThresholdsAreApplied() {
        val result = ArabicTextMatcher(
            MatcherConfig(
                gradeThresholds = GradeThresholds(hard = 40, good = 50, easy = 90)
            )
        ).match("الحمد لله رب العالمين", "الحمد لله")

        assertEquals(50, result.score)
        assertEquals(RecallGrade.GOOD, result.grade)
    }

    @Test
    fun seededRandomizedCasesStayWithinBoundsAndAreDeterministic() {
        val random = Random(2026)
        val vocabulary =
            listOf("الله", "الحمد", "رب", "العالمين", "الرحمن", "الرحيم", "لا", "إله", "أكبر")
        repeat(100) {
            val expected = List(random.nextInt(0, 8)) {
                vocabulary.random(random)
            }.joinToString(" ")
            val transcript = expected
                .split(" ")
                .filter { word -> word.isNotEmpty() && random.nextDouble() > 0.2 }
                .map { word -> if (random.nextInt(4) == 0) vocabulary.random(random) else word }
                .joinToString(" ")
            val result = matcher.match(expected, transcript)

            assertTrue(result.score in 0..100)
            assertEquals(
                result.expectedCount,
                result.matchedCount + result.nearMatchCount + result.missedCount
            )
            assertTrue(result.extraCount <= result.transcriptCount)
            assertTrue(
                result.alignment.zipWithNext().all { (first, second) ->
                    first.alignmentIndex <= second.alignmentIndex
                }
            )
            assertEquals(result, matcher.match(expected, transcript))
        }
    }
}
