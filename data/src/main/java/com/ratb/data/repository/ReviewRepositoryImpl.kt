package com.ratb.data.repository

import androidx.room.withTransaction
import com.ratb.core.model.DailyStats
import com.ratb.core.model.LearningState
import com.ratb.core.model.ReviewLog
import com.ratb.core.model.ZekrProgress
import com.ratb.data.local.RatbDatabase
import com.ratb.data.local.dao.DailyStatsDao
import com.ratb.data.local.dao.ProgressDao
import com.ratb.data.local.dao.ReviewLogDao
import com.ratb.data.local.entity.DailyStatsEntity
import com.ratb.data.mapper.toDomain
import com.ratb.data.mapper.toEntity
import com.ratb.domain.common.Clock
import com.ratb.domain.repository.ReviewRepository
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
@Suppress("TooManyFunctions")
class ReviewRepositoryImpl
@Inject
constructor(
    private val reviewLogDao: ReviewLogDao,
    private val dailyStatsDao: DailyStatsDao,
    private val progressDao: ProgressDao,
    private val database: RatbDatabase,
    private val clock: Clock
) : ReviewRepository {
    override fun observeRecentReviews(limit: Int): Flow<List<ReviewLog>> =
        reviewLogDao.observeRecent(limit).map { logs -> logs.map { it.toDomain() } }

    override fun observeDailyStats(from: LocalDate, to: LocalDate): Flow<List<DailyStats>> =
        dailyStatsDao.observeBetween(from.toEpochDay(), to.toEpochDay())
            .map { stats -> stats.map { it.toDomain() } }

    override suspend fun recordReview(
        log: ReviewLog,
        progress: ZekrProgress,
        studyDate: LocalDate
    ) {
        database.withTransaction {
            progressDao.upsert(progress.toEntity())
            reviewLogDao.insert(log.toEntity())
            bumpDailyStats(log, studyDate)
        }
    }

    override suspend fun recordReview(log: ReviewLog) {
        reviewLogDao.insert(log.toEntity())
    }

    private suspend fun bumpDailyStats(log: ReviewLog, studyDate: LocalDate) {
        val epochDay = studyDate.toEpochDay()
        val current = dailyStatsDao.getByDate(epochDay)
        val isNew = log.stateBefore == LearningState.NEW
        val newCount = (current?.newCount ?: 0) + if (isNew) 1 else 0
        val reviewCount = (current?.reviewCount ?: 0) + if (isNew) 0 else 1
        val total = newCount + reviewCount
        val average = rollingAverage(current?.avgScore, log.score, total)
        dailyStatsDao.upsert(
            DailyStatsEntity(
                studyDate = epochDay,
                newCount = newCount,
                reviewCount = reviewCount,
                minutes = (current?.minutes ?: 0) + (log.durationMs / MILLIS_PER_MINUTE).toInt(),
                avgScore = average,
                sessions = current?.sessions ?: 0,
                updatedAt = clock.now().toEpochMilli()
            )
        )
    }

    private fun rollingAverage(previous: Double?, score: Int?, total: Int): Double? {
        val sample = score ?: return previous
        val priorTotal = (total - 1).coerceAtLeast(1)
        val priorAverage = previous ?: sample.toDouble()
        return if (total <= 1) sample.toDouble() else (priorAverage * priorTotal + sample) / total
    }

    private companion object {
        const val MILLIS_PER_MINUTE = 60_000L
    }
}
