package com.sabbeh.core.scheduler

import com.sabbeh.core.model.LearningState
import com.sabbeh.core.model.RecallGrade
import com.sabbeh.core.model.ZekrProgress
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewSchedulerTest {
    private val scheduler = ReviewScheduler(
        settings = SchedulerSettings.Default,
        zone = ZoneId.of("UTC"),
        random = Random(7)
    )
    private val now = Instant.parse("2026-11-21T10:00:00Z")

    @Test
    fun `a new card graded good starts the first near step`() {
        val progress = scheduler.grade(progress(state = LearningState.NEW), RecallGrade.GOOD, now)

        assertEquals(LearningState.LEARNING, progress.state)
        assertEquals(0, progress.learningStep)
        assertEquals(now.plusSeconds(60), progress.dueAt)
        assertEquals(1, progress.totalReviews)
    }

    @Test
    fun `good advances through the near steps`() {
        val first = scheduler.grade(progress(state = LearningState.NEW), RecallGrade.GOOD, now)
        val second = scheduler.grade(first, RecallGrade.GOOD, first.dueAt)

        assertEquals(1, second.learningStep)
        assertEquals(first.dueAt.plusSeconds(600), second.dueAt)
    }

    @Test
    fun `hard repeats the current near step`() {
        val atStepOne = progress(
            state = LearningState.LEARNING,
            step = 1,
            dueAt = now
        )

        val result = scheduler.grade(atStepOne, RecallGrade.HARD, now)

        assertEquals(1, result.learningStep)
        assertEquals(now.plusSeconds(600), result.dueAt)
    }

    @Test
    fun `completing the evening step graduates to far repetition`() {
        val evening = progress(
            state = LearningState.LEARNING,
            step = SchedulerSettings.Default.nearStepsMinutes.size,
            dueAt = now
        )

        val result = scheduler.grade(evening, RecallGrade.GOOD, now)

        assertEquals(LearningState.REVIEW, result.state)
        assertEquals(1, result.intervalDays)
        assertEquals(1, result.repetitions)
        assertEquals(now.plus(Duration.ofDays(1)), result.dueAt)
    }

    @Test
    fun `good after graduation follows the far ramp`() {
        val graduated = progress(
            state = LearningState.REVIEW,
            interval = 1,
            repetitions = 1,
            dueAt = now
        )

        val result = scheduler.grade(graduated, RecallGrade.GOOD, now)

        assertTrue(result.intervalDays in 2..4)
        assertEquals(2, result.repetitions)
        assertEquals(LearningState.REVIEW, result.state)
    }

    @Test
    fun `again on a far review lapses into near repetition`() {
        val review = progress(
            state = LearningState.REVIEW,
            interval = 30,
            repetitions = 4,
            ease = 2.5,
            dueAt = now
        )

        val result = scheduler.grade(review, RecallGrade.AGAIN, now)

        assertEquals(LearningState.LEARNING, result.state)
        assertEquals(0, result.learningStep)
        assertEquals(0, result.intervalDays)
        assertEquals(1, result.lapses)
        assertEquals(2.3, result.easeFactor, 0.0001)
        assertEquals(now.plusSeconds(60), result.dueAt)
    }

    @Test
    fun `hard shortens the interval and lowers ease`() {
        val review = progress(
            state = LearningState.REVIEW,
            interval = 30,
            repetitions = 4,
            ease = 2.5,
            dueAt = now
        )

        val result = scheduler.grade(review, RecallGrade.HARD, now)

        assertTrue(result.intervalDays in 34..38)
        assertEquals(2.35, result.easeFactor, 0.0001)
        assertEquals(LearningState.REVIEW, result.state)
    }

    @Test
    fun `easy raises ease and reaches mastery`() {
        val review = progress(
            state = LearningState.REVIEW,
            interval = 100,
            repetitions = 8,
            ease = 2.5,
            dueAt = now
        )

        val result = scheduler.grade(review, RecallGrade.EASY, now)

        assertEquals(LearningState.MASTERED, result.state)
        assertEquals(2.65, result.easeFactor, 0.0001)
        assertTrue(result.intervalDays >= 90)
    }

    @Test
    fun `mastered stays mastered on good`() {
        val mastered = progress(
            state = LearningState.MASTERED,
            interval = 120,
            repetitions = 9,
            dueAt = now
        )

        val result = scheduler.grade(mastered, RecallGrade.GOOD, now)

        assertEquals(LearningState.MASTERED, result.state)
        assertTrue(result.intervalDays >= 120)
    }

    @Test
    fun `new cards get the first near step on again`() {
        val result = scheduler.grade(null, RecallGrade.AGAIN, now)

        assertEquals(LearningState.LEARNING, result.state)
        assertEquals(0, result.learningStep)
        assertEquals(now.plusSeconds(60), result.dueAt)
        assertNull(result.bestScore)
    }

    @Suppress("LongParameterList")
    private fun progress(
        state: LearningState,
        step: Int = 0,
        interval: Int = 0,
        repetitions: Int = 0,
        ease: Double = 2.5,
        dueAt: Instant = now
    ): ZekrProgress = ZekrProgress(
        zekrId = "zekr",
        state = state,
        learningStep = step,
        intervalDays = interval,
        repetitions = repetitions,
        easeFactor = ease,
        dueAt = dueAt,
        createdAt = now,
        updatedAt = now
    )
}
