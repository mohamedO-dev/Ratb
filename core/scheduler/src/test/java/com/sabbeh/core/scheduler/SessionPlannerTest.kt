package com.sabbeh.core.scheduler

import com.sabbeh.core.model.LearningState
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionPlannerTest {
    private val now = Instant.parse("2026-11-21T10:00:00Z")
    private val planner = SessionPlanner(SchedulerSettings.Default)

    @Test
    fun `caps new cards per day`() {
        val candidates = (1..10).map {
            candidate("new-$it", LearningState.NEW)
        }

        val queue = planner.plan(candidates, now)

        assertEquals(5, queue.size)
    }

    @Test
    fun `caps far reviews and respects already completed work`() {
        val candidates = (1..10).map {
            candidate("review-$it", LearningState.REVIEW)
        }

        val queue = planner.plan(
            candidates,
            now,
            completedReviewsToday = 48
        )

        assertEquals(2, queue.size)
    }

    @Test
    fun `future cards are not scheduled`() {
        val candidates = listOf(
            candidate("later", LearningState.REVIEW, dueAt = now.plusSeconds(3_600)),
            candidate("now", LearningState.LEARNING, dueAt = now)
        )

        val queue = planner.plan(candidates, now)

        assertEquals("now", queue.next()?.zekrId)
        assertNull(queue.next())
    }

    @Test
    fun `due near cards come before far reviews and new cards`() {
        val queue = planner.plan(
            listOf(
                candidate("new", LearningState.NEW),
                candidate("far", LearningState.REVIEW),
                candidate("near", LearningState.LEARNING)
            ),
            now,
            completedReviewsToday = 0
        )

        assertEquals("near", queue.next()?.zekrId)
        assertEquals("far", queue.next()?.zekrId)
        assertEquals("new", queue.next()?.zekrId)
    }

    @Test
    fun `again is reinserted after the configured gap`() {
        val queue = SessionQueue(
            listOf(
                candidate("a", LearningState.LEARNING),
                candidate("b", LearningState.LEARNING),
                candidate("c", LearningState.LEARNING),
                candidate("d", LearningState.LEARNING)
            ),
            gap = 2
        )

        val first = queue.next()
        queue.requeue(first!!)

        assertEquals("b", queue.next()?.zekrId)
        assertEquals("c", queue.next()?.zekrId)
        assertEquals("a", queue.next()?.zekrId)
    }

    private fun candidate(
        id: String,
        state: LearningState,
        dueAt: Instant = now
    ): SessionCandidate = SessionCandidate(id, state, dueAt)
}
