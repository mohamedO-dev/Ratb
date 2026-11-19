package com.sabbeh.core.model

import java.time.Instant

enum class ReviewMode {
    READ,
    LISTEN,
    RECITE
}

enum class RecallGrade {
    AGAIN,
    HARD,
    GOOD,
    EASY
}

data class ReviewLog(
    val id: String,
    val zekrId: String,
    val reviewedAt: Instant,
    val mode: ReviewMode,
    val score: Int? = null,
    val grade: RecallGrade? = null,
    val transcript: String? = null,
    val durationMs: Long = 0,
    val stateBefore: LearningState,
    val stateAfter: LearningState,
    val intervalAfter: Int? = null,
    val easeAfter: Double? = null,
    val lapsesAfter: Int? = null
)
