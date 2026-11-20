package com.sabbeh.core.arabic

import com.sabbeh.core.model.RecallGrade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MatcherConfigTest {
    @Test
    fun defaultsMatchTheDocumentedValues() {
        val config = MatcherConfig.Default

        assertEquals(85, config.passThreshold)
        assertEquals(0.85, config.matchThreshold, 0.0)
        assertEquals(0.60, config.nearMatchThreshold, 0.0)
        assertEquals(0.7, config.nearMatchCredit, 0.0)
        assertEquals(2, config.extraWordPenalty)
        assertEquals(10, config.maxExtraWordPenalty)
        assertEquals(GradeThresholds(60, 80, 95), config.gradeThresholds)
        assertEquals(ArabicNormalizationOptions.Default, config.normalization)
    }

    @Test
    fun gradeBoundariesAreInclusiveAtTheLowerEdge() {
        val config = MatcherConfig.Default

        assertEquals(RecallGrade.AGAIN, config.gradeFor(0))
        assertEquals(RecallGrade.AGAIN, config.gradeFor(59))
        assertEquals(RecallGrade.HARD, config.gradeFor(60))
        assertEquals(RecallGrade.HARD, config.gradeFor(79))
        assertEquals(RecallGrade.GOOD, config.gradeFor(80))
        assertEquals(RecallGrade.GOOD, config.gradeFor(94))
        assertEquals(RecallGrade.EASY, config.gradeFor(95))
        assertEquals(RecallGrade.EASY, config.gradeFor(100))
    }

    @Test
    fun customThresholdsAreHonored() {
        val config = MatcherConfig(
            gradeThresholds = GradeThresholds(hard = 30, good = 40, easy = 70)
        )

        assertEquals(RecallGrade.AGAIN, config.gradeFor(29))
        assertEquals(RecallGrade.HARD, config.gradeFor(30))
        assertEquals(RecallGrade.GOOD, config.gradeFor(40))
        assertEquals(RecallGrade.EASY, config.gradeFor(70))
    }

    @Test
    fun rejectsOutOfRangeOrMisorderedValues() {
        assertThrows(IllegalArgumentException::class.java) {
            GradeThresholds(hard = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GradeThresholds(hard = 101)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GradeThresholds(good = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GradeThresholds(good = 101)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GradeThresholds(easy = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GradeThresholds(easy = 101)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GradeThresholds(hard = 80, good = 60)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GradeThresholds(good = 96, easy = 95)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MatcherConfig(passThreshold = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MatcherConfig(passThreshold = 101)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MatcherConfig(matchThreshold = -0.1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MatcherConfig(matchThreshold = 1.1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MatcherConfig(nearMatchThreshold = -0.1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MatcherConfig(nearMatchThreshold = 0.9, matchThreshold = 0.8)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MatcherConfig(nearMatchCredit = -0.1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MatcherConfig(nearMatchCredit = 1.1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MatcherConfig(extraWordPenalty = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MatcherConfig(maxExtraWordPenalty = -1)
        }
    }
}
