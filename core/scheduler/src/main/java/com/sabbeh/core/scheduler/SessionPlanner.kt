package com.sabbeh.core.scheduler

import com.sabbeh.core.model.LearningState
import java.time.Instant

/** One card the session can present. */
data class SessionCandidate(val zekrId: String, val state: LearningState, val dueAt: Instant)

/** A session queue plus in-session `AGAIN` reinsertion. */
class SessionQueue(
    initial: List<SessionCandidate>,
    private val gap: Int = SchedulerSettings.DEFAULT_IN_SESSION_GAP
) {
    private val items = initial.toMutableList()
    private var cursor = 0

    val size: Int
        get() = items.size

    val remaining: Int
        get() = (items.size - cursor).coerceAtLeast(0)

    fun next(): SessionCandidate? {
        if (cursor >= items.size) return null
        return items[cursor++]
    }

    /** Reinserts [candidate] after [gap] other cards, or at the end. */
    fun requeue(candidate: SessionCandidate) {
        val position = (cursor + gap).coerceAtMost(items.size)
        items.add(position, candidate)
    }
}

/**
 * Builds a session queue: due learning cards first, then due far reviews, then
 * new cards, each capped per study day. The cap applies to cards scheduled for
 * the first time in this session; requeued cards are not counted again.
 */
class SessionPlanner(private val settings: SchedulerSettings = SchedulerSettings.Default) {
    fun plan(
        candidates: List<SessionCandidate>,
        now: Instant,
        completedNewToday: Int = 0,
        completedReviewsToday: Int = 0
    ): SessionQueue {
        val newAllowance = (settings.newPerDay - completedNewToday).coerceAtLeast(0)
        val reviewAllowance = (settings.reviewsPerDay - completedReviewsToday).coerceAtLeast(0)

        val dueLearning = candidates
            .filter { it.isNear() && !it.dueAt.isAfter(now) }
            .sortedBy(SessionCandidate::dueAt)
        val dueReviews = candidates
            .filter { it.isFar() && !it.dueAt.isAfter(now) }
            .sortedBy(SessionCandidate::dueAt)
            .take(reviewAllowance)
        val newCards = candidates
            .filter { it.state == LearningState.NEW }
            .sortedBy(SessionCandidate::dueAt)
            .take(newAllowance)

        val ordered = interleave(dueReviews, newCards)
        return SessionQueue(dueLearning + ordered, settings.inSessionGap)
    }

    private fun interleave(
        reviews: List<SessionCandidate>,
        newCards: List<SessionCandidate>
    ): List<SessionCandidate> {
        val result = mutableListOf<SessionCandidate>()
        var newIndex = 0
        var reviewIndex = 0
        while (newIndex < newCards.size || reviewIndex < reviews.size) {
            if (reviewIndex < reviews.size) result += reviews[reviewIndex++]
            if (newIndex < newCards.size) result += newCards[newIndex++]
        }
        return result
    }

    private fun SessionCandidate.isNear(): Boolean =
        state == LearningState.LEARNING || state == LearningState.LAPSED

    private fun SessionCandidate.isFar(): Boolean =
        state == LearningState.REVIEW || state == LearningState.MASTERED
}
