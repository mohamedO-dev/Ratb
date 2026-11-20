package com.sabbeh.core.arabic

import com.sabbeh.core.model.RecallGrade

private const val MIN_SCORE = 0
private const val MAX_SCORE = 100
private const val MIN_SIMILARITY = 0.0
private const val MAX_SIMILARITY = 1.0

/**
 * Configurable score boundaries for recall grades.
 *
 * Scores below [hard] are [RecallGrade.AGAIN], below [good] are
 * [RecallGrade.HARD], below [easy] are [RecallGrade.GOOD], and the rest are
 * [RecallGrade.EASY].
 */
data class GradeThresholds(val hard: Int = 60, val good: Int = 80, val easy: Int = 95) {
    init {
        require(hard in MIN_SCORE..MAX_SCORE) { "hard must be between 0 and 100" }
        require(good in MIN_SCORE..MAX_SCORE) { "good must be between 0 and 100" }
        require(easy in MIN_SCORE..MAX_SCORE) { "easy must be between 0 and 100" }
        require(hard <= good && good <= easy) {
            "grade thresholds must be non-decreasing"
        }
    }

    companion object {
        val Default = GradeThresholds()
    }
}

/**
 * Matcher limits and weights. Defaults implement PLAN.md §6.
 *
 * The default pass threshold (85) is intentionally stricter than the default
 * GOOD grade floor (80), so a score of 82 can be GOOD for scheduling while not
 * passing the visible recitation check.
 */
data class MatcherConfig(
    val passThreshold: Int = 85,
    val matchThreshold: Double = 0.85,
    val nearMatchThreshold: Double = 0.60,
    val nearMatchCredit: Double = 0.7,
    val extraWordPenalty: Int = 2,
    val maxExtraWordPenalty: Int = 10,
    val gradeThresholds: GradeThresholds = GradeThresholds.Default,
    val normalization: ArabicNormalizationOptions = ArabicNormalizationOptions.Default
) {
    init {
        require(passThreshold in MIN_SCORE..MAX_SCORE) {
            "passThreshold must be between 0 and 100"
        }
        require(matchThreshold in MIN_SIMILARITY..MAX_SIMILARITY) {
            "matchThreshold must be between 0.0 and 1.0"
        }
        require(nearMatchThreshold in MIN_SIMILARITY..matchThreshold) {
            "nearMatchThreshold must be between 0.0 and matchThreshold"
        }
        require(nearMatchCredit in MIN_SIMILARITY..MAX_SIMILARITY) {
            "nearMatchCredit must be between 0.0 and 1.0"
        }
        require(extraWordPenalty >= MIN_SCORE) {
            "extraWordPenalty must be non-negative"
        }
        require(maxExtraWordPenalty >= MIN_SCORE) {
            "maxExtraWordPenalty must be non-negative"
        }
    }

    fun gradeFor(score: Int): RecallGrade = when {
        score < gradeThresholds.hard -> RecallGrade.AGAIN
        score < gradeThresholds.good -> RecallGrade.HARD
        score < gradeThresholds.easy -> RecallGrade.GOOD
        else -> RecallGrade.EASY
    }

    companion object {
        val Default = MatcherConfig()
    }
}
