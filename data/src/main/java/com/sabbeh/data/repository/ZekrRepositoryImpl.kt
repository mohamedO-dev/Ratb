package com.sabbeh.data.repository

import androidx.room.withTransaction
import com.sabbeh.core.arabic.ArabicNormalizer
import com.sabbeh.core.model.Zekr
import com.sabbeh.data.local.SabbehDatabase
import com.sabbeh.data.local.dao.ZekrDao
import com.sabbeh.data.mapper.toDomain
import com.sabbeh.data.mapper.toEntity
import com.sabbeh.domain.common.Clock
import com.sabbeh.domain.repository.ZekrRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@Singleton
class ZekrRepositoryImpl
@Inject
constructor(
    private val zekrDao: ZekrDao,
    private val database: SabbehDatabase,
    private val clock: Clock
) : ZekrRepository {
    override fun observeZekrs(bookId: String): Flow<List<Zekr>> =
        zekrDao.observeForBook(bookId).map { azkar -> azkar.map { it.toDomain() } }

    override fun observeAllZekrs(): Flow<List<Zekr>> =
        zekrDao.observeAll().map { azkar -> azkar.map { it.toDomain() } }

    override suspend fun getAllZekrs(): List<Zekr> = zekrDao.getAll().map { it.toDomain() }

    override fun observeZekr(zekrId: String): Flow<Zekr?> =
        zekrDao.observeById(zekrId).map { it?.toDomain() }

    override fun searchZekrs(query: String): Flow<List<Zekr>> {
        val normalized = ArabicNormalizer.normalizeForSearch(query)
        if (normalized.isBlank()) return flowOf(emptyList())
        return zekrDao.search(ArabicNormalizer.toLikePattern(normalized))
            .map { azkar -> azkar.map { it.toDomain() } }
    }

    override suspend fun getZekr(zekrId: String): Zekr? = zekrDao.getById(zekrId)?.toDomain()

    override suspend fun upsertZekr(zekr: Zekr) {
        val updated = zekr.copy(updatedAt = clock.now())
        zekrDao.upsert(
            updated.toEntity(
                arabicTextNormalized = ArabicNormalizer.normalizeForSearch(updated.arabicText),
                translationNormalized = ArabicNormalizer.normalizeForSearch(
                    updated.translation.orEmpty()
                ),
                categoryNormalized = ArabicNormalizer.normalizeForSearch(
                    updated.category.orEmpty()
                )
            )
        )
    }

    override suspend fun deleteZekr(zekrId: String) {
        zekrDao.deleteById(zekrId)
    }

    override suspend fun reorderZekrs(bookId: String, orderedZekrIds: List<String>) {
        if (orderedZekrIds.isEmpty()) return
        val now = clock.now().toEpochMilli()
        database.withTransaction {
            orderedZekrIds.forEachIndexed { index, zekrId ->
                zekrDao.updateOrderIndex(zekrId, index, now)
            }
        }
    }

    override suspend fun nextOrderIndex(bookId: String): Int = zekrDao.nextOrderIndex(bookId)
}
