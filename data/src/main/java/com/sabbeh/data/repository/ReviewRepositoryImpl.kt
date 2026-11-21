package com.sabbeh.data.repository

import com.sabbeh.core.model.DailyStats
import com.sabbeh.core.model.ReviewLog
import com.sabbeh.data.local.dao.DailyStatsDao
import com.sabbeh.data.local.dao.ReviewLogDao
import com.sabbeh.data.mapper.toDomain
import com.sabbeh.data.mapper.toEntity
import com.sabbeh.domain.repository.ReviewRepository
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class ReviewRepositoryImpl
@Inject
constructor(
    private val reviewLogDao: ReviewLogDao,
    private val dailyStatsDao: DailyStatsDao
) : ReviewRepository {
    override fun observeRecentReviews(limit: Int): Flow<List<ReviewLog>> =
        reviewLogDao.observeRecent(limit).map { logs -> logs.map { it.toDomain() } }

    override fun observeDailyStats(from: LocalDate, to: LocalDate): Flow<List<DailyStats>> =
        dailyStatsDao.observeBetween(from.toEpochDay(), to.toEpochDay())
            .map { stats -> stats.map { it.toDomain() } }

    override suspend fun recordReview(log: ReviewLog) {
        reviewLogDao.insert(log.toEntity())
    }
}
