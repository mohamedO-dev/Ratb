package com.sabbeh.core.model

import java.time.Instant

enum class LearningState {
    NEW,
    LEARNING,
    REVIEW,
    LAPSED,
    MASTERED
}

data class ZekrProgress(
    val zekrId: String,
    val state: LearningState = LearningState.NEW,
    val intervalDays: Int = 0,
    val easeFactor: Double = 2.5,
    val repetitions: Int = 0,
    val lapses: Int = 0,
    val learningStep: Int = 0,
    val dueAt: Instant,
    val lastReviewedAt: Instant? = null,
    val bestScore: Int? = null,
    val totalReviews: Int = 0,
    val createdAt: Instant,
    val updatedAt: Instant
)
