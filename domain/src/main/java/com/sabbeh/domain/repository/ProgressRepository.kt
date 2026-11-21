package com.sabbeh.domain.repository

import com.sabbeh.core.model.ZekrProgress
import java.time.Instant
import kotlinx.coroutines.flow.Flow

interface ProgressRepository {
    fun observeProgress(zekrId: String): Flow<ZekrProgress?>

    fun observeAll(): Flow<List<ZekrProgress>>

    fun observeDueProgress(now: Instant): Flow<List<ZekrProgress>>

    suspend fun getProgress(zekrId: String): ZekrProgress?

    suspend fun getAll(): List<ZekrProgress>

    suspend fun upsertProgress(progress: ZekrProgress)
}
