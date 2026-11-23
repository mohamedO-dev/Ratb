package com.sabbeh.data.backup

import kotlinx.serialization.Serializable

@Serializable
data class BackupFile(
    val formatVersion: Int = CURRENT_VERSION,
    val exportedAtEpochMillis: Long = 0,
    val books: List<BackupBook> = emptyList(),
    val azkar: List<BackupZekr> = emptyList(),
    val progress: List<BackupProgress> = emptyList(),
    val reviewLogs: List<BackupReviewLog> = emptyList(),
    val dailyStats: List<BackupDailyStats> = emptyList()
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

@Serializable
data class BackupBook(
    val id: String,
    val title: String,
    val author: String? = null,
    val description: String? = null,
    val language: String = "ar",
    val sourceNote: String? = null,
    val coverColor: Long = 0xFF0F5132,
    val coverIcon: String = "book",
    val isBundled: Boolean = false,
    val bundledKey: String? = null,
    val contentVersion: Int = 0,
    val sortOrder: Int = 0,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BackupZekr(
    val id: String,
    val bookId: String,
    val orderIndex: Int,
    val arabicText: String,
    val translation: String? = null,
    val explanation: String? = null,
    val sourceRef: String? = null,
    val repeatCount: Int = 1,
    val category: String? = null,
    val audioUri: String? = null,
    val audioDisplayName: String? = null,
    val sourceKey: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BackupProgress(
    val zekrId: String,
    val state: String,
    val intervalDays: Int,
    val easeFactor: Double,
    val repetitions: Int,
    val lapses: Int,
    val learningStep: Int,
    val dueAt: Long,
    val lastReviewedAt: Long? = null,
    val bestScore: Int? = null,
    val totalReviews: Int,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BackupReviewLog(
    val id: String,
    val zekrId: String,
    val reviewedAt: Long,
    val mode: String,
    val score: Int? = null,
    val grade: String? = null,
    val durationMs: Long = 0,
    val stateBefore: String,
    val stateAfter: String,
    val intervalAfter: Int? = null,
    val easeAfter: Double? = null,
    val lapsesAfter: Int? = null
)

@Serializable
data class BackupDailyStats(
    val studyDate: Long,
    val newCount: Int = 0,
    val reviewCount: Int = 0,
    val minutes: Int = 0,
    val avgScore: Double? = null,
    val sessions: Int = 0
)
