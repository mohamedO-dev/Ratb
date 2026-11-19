package com.sabbeh.domain.repository

import com.sabbeh.core.model.DailyStats
import com.sabbeh.core.model.ReviewLog
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface ReviewRepository {
    fun observeRecentReviews(limit: Int): Flow<List<ReviewLog>>

    fun observeDailyStats(from: LocalDate, to: LocalDate): Flow<List<DailyStats>>

    suspend fun recordReview(log: ReviewLog)
}
