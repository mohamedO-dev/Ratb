package com.sabbeh.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "review_logs",
    foreignKeys = [
        ForeignKey(
            entity = ZekrEntity::class,
            parentColumns = ["id"],
            childColumns = ["zekrId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["zekrId", "reviewedAt"]),
        Index(value = ["reviewedAt"])
    ]
)
data class ReviewLogEntity(
    @PrimaryKey val id: String,
    val zekrId: String,
    val reviewedAt: Long,
    val mode: String,
    val score: Int? = null,
    val grade: String? = null,
    val transcript: String? = null,
    val durationMs: Long = 0,
    val stateBefore: String,
    val stateAfter: String,
    val intervalAfter: Int? = null,
    val easeAfter: Double? = null,
    val lapsesAfter: Int? = null
)
