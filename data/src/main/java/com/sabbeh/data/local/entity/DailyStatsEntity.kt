package com.sabbeh.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_stats")
data class DailyStatsEntity(
    /** Local study date as an epoch day, respecting the configured day-start hour. */
    @PrimaryKey val studyDate: Long,
    val newCount: Int = 0,
    val reviewCount: Int = 0,
    val minutes: Int = 0,
    val avgScore: Double? = null,
    val sessions: Int = 0,
    val updatedAt: Long
)
