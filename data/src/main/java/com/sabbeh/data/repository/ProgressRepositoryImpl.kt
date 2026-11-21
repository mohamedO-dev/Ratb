package com.sabbeh.data.repository

import com.sabbeh.core.model.ZekrProgress
import com.sabbeh.data.local.dao.ProgressDao
import com.sabbeh.data.mapper.toDomain
import com.sabbeh.data.mapper.toEntity
import com.sabbeh.domain.repository.ProgressRepository
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class ProgressRepositoryImpl
@Inject
constructor(private val progressDao: ProgressDao) :
    ProgressRepository {
    override fun observeProgress(zekrId: String): Flow<ZekrProgress?> =
        progressDao.observeById(zekrId).map { it?.toDomain() }

    override fun observeAll(): Flow<List<ZekrProgress>> =
        progressDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeDueProgress(now: Instant): Flow<List<ZekrProgress>> =
        progressDao.observeDue(now.toEpochMilli()).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getProgress(zekrId: String): ZekrProgress? =
        progressDao.getById(zekrId)?.toDomain()

    override suspend fun getAll(): List<ZekrProgress> = progressDao.getAll().map { it.toDomain() }

    override suspend fun upsertProgress(progress: ZekrProgress) {
        progressDao.upsert(progress.toEntity())
    }
}
