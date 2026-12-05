package com.ratb.domain.repository

import com.ratb.core.model.DailyStats
import com.ratb.core.model.ReviewLog
import com.ratb.core.model.ZekrProgress
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface ReviewRepository {
    fun observeRecentReviews(limit: Int): Flow<List<ReviewLog>>

    fun observeDailyStats(from: LocalDate, to: LocalDate): Flow<List<DailyStats>>

    /** Atomically stores the log, the new progress row, and today's counters. */
    suspend fun recordReview(log: ReviewLog, progress: ZekrProgress, studyDate: LocalDate)

    suspend fun recordReview(log: ReviewLog)
}
