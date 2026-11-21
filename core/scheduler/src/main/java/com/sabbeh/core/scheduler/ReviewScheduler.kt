package com.sabbeh.core.scheduler

import com.sabbeh.core.model.LearningState
import com.sabbeh.core.model.RecallGrade
import com.sabbeh.core.model.ZekrProgress
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure near/far repetition scheduler.
 *
 * Near repetition runs through [SchedulerSettings.nearStepsMinutes] and then a
 * same-evening step. Completing the evening step graduates the card into the
 * SM-2-style far schedule. Every input (clock, zone, randomness) is injected, so
 * tests are deterministic.
 */
class ReviewScheduler(
    private val settings: SchedulerSettings = SchedulerSettings.Default,
    private val zone: ZoneId = ZoneId.of("UTC"),
    private val random: Random = Random.Default
) {
    fun grade(
        progress: ZekrProgress?,
        grade: RecallGrade,
        now: Instant,
        score: Int? = null
    ): ZekrProgress {
        val current = progress ?: newProgress(now)
        val next = when (current.state) {
            LearningState.NEW -> gradeNew(current, grade, now)
            LearningState.LEARNING, LearningState.LAPSED -> gradeNear(current, grade, now)
            LearningState.REVIEW, LearningState.MASTERED -> gradeFar(current, grade, now)
        }
        return next.copy(
            bestScore = listOfNotNull(current.bestScore, score).maxOrNull(),
            totalReviews = current.totalReviews + 1,
            lastReviewedAt = now,
            updatedAt = now
        )
    }

    private fun newProgress(now: Instant): ZekrProgress = ZekrProgress(
        zekrId = "",
        state = LearningState.NEW,
        dueAt = now,
        createdAt = now,
        updatedAt = now
    )

    private fun gradeNew(progress: ZekrProgress, grade: RecallGrade, now: Instant): ZekrProgress {
        val targetStep = when (grade) {
            RecallGrade.AGAIN, RecallGrade.HARD, RecallGrade.GOOD -> 0
            RecallGrade.EASY -> 1
        }
        return enterNear(progress, targetStep, now)
    }

    private fun gradeNear(progress: ZekrProgress, grade: RecallGrade, now: Instant): ZekrProgress {
        val targetStep = when (grade) {
            RecallGrade.AGAIN -> 0
            RecallGrade.HARD -> progress.learningStep
            RecallGrade.GOOD -> progress.learningStep + 1
            RecallGrade.EASY -> progress.learningStep + 2
        }
        return enterNear(progress, targetStep, now)
    }

    private fun enterNear(progress: ZekrProgress, step: Int, now: Instant): ZekrProgress {
        if (step > settings.nearStepsMinutes.size) {
            return graduate(progress, now)
        }
        val due = if (step == settings.nearStepsMinutes.size) {
            StudyDay.eveningDue(now, settings, zone)
        } else {
            now.plusSeconds(settings.nearStepsMinutes[step] * SECONDS_PER_MINUTE)
        }
        return progress.copy(
            state = LearningState.LEARNING,
            learningStep = step,
            intervalDays = 0,
            dueAt = due
        )
    }

    private fun graduate(progress: ZekrProgress, now: Instant): ZekrProgress {
        val interval = FIRST_FAR_INTERVAL_DAYS
        return progress.copy(
            state = LearningState.REVIEW,
            learningStep = 0,
            intervalDays = interval,
            repetitions = 1,
            dueAt = now.plusSeconds(interval * SECONDS_PER_DAY)
        )
    }

    private fun gradeFar(progress: ZekrProgress, grade: RecallGrade, now: Instant): ZekrProgress {
        if (grade == RecallGrade.AGAIN) {
            val lapsedEase = (progress.easeFactor - EASE_LAPSE_PENALTY)
                .coerceAtLeast(settings.minEase)
            val lapsed = progress.copy(
                state = LearningState.LEARNING,
                learningStep = 0,
                intervalDays = 0,
                repetitions = 0,
                lapses = progress.lapses + 1,
                easeFactor = lapsedEase,
                dueAt = now.plusSeconds(settings.nearStepsMinutes[0] * SECONDS_PER_MINUTE)
            )
            return lapsed
        }

        val previousInterval = progress.intervalDays.coerceAtLeast(1)
        val baseInterval = when (grade) {
            RecallGrade.HARD -> previousInterval * HARD_INTERVAL_MULTIPLIER
            RecallGrade.GOOD -> nextRampInterval(previousInterval, progress).toDouble()
            RecallGrade.EASY -> nextRampInterval(previousInterval, progress).toDouble() *
                EASY_MULTIPLIER
            RecallGrade.AGAIN -> error("handled above")
        }
        val interval = fuzzedInterval(baseInterval)
        val ease = when (grade) {
            RecallGrade.HARD -> (progress.easeFactor - EASE_HARD_PENALTY)
                .coerceAtLeast(settings.minEase)
            RecallGrade.EASY -> (progress.easeFactor + EASE_EASY_BONUS)
                .coerceAtMost(settings.maxEase)
            else -> progress.easeFactor
        }
        return progress.copy(
            state = if (interval >= settings.masteredAfterDays) {
                LearningState.MASTERED
            } else {
                LearningState.REVIEW
            },
            intervalDays = interval,
            easeFactor = ease,
            repetitions = progress.repetitions + 1,
            dueAt = now.plusSeconds(interval * SECONDS_PER_DAY)
        )
    }

    private fun nextRampInterval(previousInterval: Int, progress: ZekrProgress): Int {
        val repetition = progress.repetitions
        return if (repetition < FAR_RAMP_DAYS.size) {
            FAR_RAMP_DAYS[repetition]
        } else {
            (previousInterval * progress.easeFactor).roundToInt().coerceAtLeast(1)
        }
    }

    private fun fuzzedInterval(rawDays: Double): Int {
        val base = rawDays.roundToInt().coerceAtLeast(MIN_INTERVAL_DAYS)
        if (settings.intervalFuzzPercent == 0) return base
        val spread = settings.intervalFuzzPercent / PERCENT_DIVISOR
        val factor = 1.0 + (random.nextDouble() * FUZZ_RANGE - FUZZ_OFFSET) * spread
        return (base * factor).roundToInt().coerceAtLeast(MIN_INTERVAL_DAYS)
    }

    private companion object {
        const val SECONDS_PER_MINUTE = 60L
        const val SECONDS_PER_DAY = 86_400L
        const val FIRST_FAR_INTERVAL_DAYS = 1
        const val MIN_INTERVAL_DAYS = 1
        const val FUZZ_RANGE = 2.0
        const val PERCENT_DIVISOR = 100.0
        const val FUZZ_OFFSET = 1.0
        const val HARD_INTERVAL_MULTIPLIER = 1.2
        const val EASY_MULTIPLIER = 1.3
        const val EASE_LAPSE_PENALTY = 0.20
        const val EASE_HARD_PENALTY = 0.15
        const val EASE_EASY_BONUS = 0.15
        val FAR_RAMP_DAYS = listOf(1, 3, 7, 14, 30, 60, 120)
    }
}
