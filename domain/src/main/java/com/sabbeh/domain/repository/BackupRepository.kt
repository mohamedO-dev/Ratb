package com.sabbeh.domain.repository

data class BackupSummary(
    val books: Int,
    val azkar: Int,
    val progress: Int,
    val reviewLogs: Int,
    val dailyStats: Int
)

interface BackupRepository {
    /** Versioned JSON containing text, progress, logs, and stats; never audio bytes. */
    suspend fun export(): String

    suspend fun import(json: String, replaceExisting: Boolean): BackupSummary
}
