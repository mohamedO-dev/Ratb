package com.sabbeh.data.mapper

import com.sabbeh.core.model.DailyStats
import com.sabbeh.data.local.entity.DailyStatsEntity
import java.time.LocalDate

fun DailyStatsEntity.toDomain(): DailyStats = DailyStats(
    studyDate = LocalDate.ofEpochDay(studyDate),
    newCount = newCount,
    reviewCount = reviewCount,
    minutes = minutes,
    avgScore = avgScore,
    sessions = sessions
)

fun DailyStats.toEntity(updatedAt: Long): DailyStatsEntity = DailyStatsEntity(
    studyDate = studyDate.toEpochDay(),
    newCount = newCount,
    reviewCount = reviewCount,
    minutes = minutes,
    avgScore = avgScore,
    sessions = sessions,
    updatedAt = updatedAt
)
