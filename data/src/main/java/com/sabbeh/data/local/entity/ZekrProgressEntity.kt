package com.sabbeh.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "zekr_progress",
    foreignKeys = [
        ForeignKey(
            entity = ZekrEntity::class,
            parentColumns = ["id"],
            childColumns = ["zekrId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["state"]),
        Index(value = ["dueAt"]),
        Index(value = ["lastReviewedAt"])
    ]
)
data class ZekrProgressEntity(
    @PrimaryKey val zekrId: String,
    val state: String = "NEW",
    val intervalDays: Int = 0,
    val easeFactor: Double = 2.5,
    val repetitions: Int = 0,
    val lapses: Int = 0,
    val learningStep: Int = 0,
    val dueAt: Long,
    val lastReviewedAt: Long? = null,
    val bestScore: Int? = null,
    val totalReviews: Int = 0,
    val createdAt: Long,
    val updatedAt: Long
)
