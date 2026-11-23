package com.sabbeh.data.repository

import androidx.room.withTransaction
import com.sabbeh.core.arabic.ArabicNormalizer
import com.sabbeh.data.backup.BackupBook
import com.sabbeh.data.backup.BackupCodec
import com.sabbeh.data.backup.BackupDailyStats
import com.sabbeh.data.backup.BackupFile
import com.sabbeh.data.backup.BackupProgress
import com.sabbeh.data.backup.BackupReviewLog
import com.sabbeh.data.backup.BackupZekr
import com.sabbeh.data.local.SabbehDatabase
import com.sabbeh.data.local.dao.BookDao
import com.sabbeh.data.local.dao.DailyStatsDao
import com.sabbeh.data.local.dao.ProgressDao
import com.sabbeh.data.local.dao.ReviewLogDao
import com.sabbeh.data.local.dao.ZekrDao
import com.sabbeh.data.local.entity.BookEntity
import com.sabbeh.data.local.entity.DailyStatsEntity
import com.sabbeh.data.local.entity.ReviewLogEntity
import com.sabbeh.data.local.entity.ZekrEntity
import com.sabbeh.data.local.entity.ZekrProgressEntity
import com.sabbeh.domain.common.Clock
import com.sabbeh.domain.repository.BackupRepository
import com.sabbeh.domain.repository.BackupSummary
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@Suppress("TooManyFunctions", "LongParameterList")
class BackupRepositoryImpl
@Inject
constructor(
    private val database: SabbehDatabase,
    private val bookDao: BookDao,
    private val zekrDao: ZekrDao,
    private val progressDao: ProgressDao,
    private val reviewLogDao: ReviewLogDao,
    private val dailyStatsDao: DailyStatsDao,
    private val clock: Clock
) : BackupRepository {
    override suspend fun export(): String = BackupCodec.encode(
        BackupFile(
            exportedAtEpochMillis = clock.now().toEpochMilli(),
            books = bookDao.getAll().map { it.toBackup() },
            azkar = zekrDao.getAll().map { it.toBackup() },
            progress = progressDao.getAll().map { it.toBackup() },
            reviewLogs = reviewLogDao.getAll().map { it.toBackup() },
            dailyStats = dailyStatsDao.getAll().map { it.toBackup() }
        )
    )

    override suspend fun import(json: String, replaceExisting: Boolean): BackupSummary {
        val file = BackupCodec.decode(json)
        validate(file)
        database.withTransaction {
            if (replaceExisting) {
                bookDao.deleteAll()
                reviewLogDao.deleteAll()
                dailyStatsDao.deleteAll()
            }
            bookDao.upsertAll(file.books.map { it.toEntity() })
            zekrDao.upsertAll(file.azkar.map { it.toEntity() })
            progressDao.upsertAll(file.progress.map { it.toEntity() })
            reviewLogDao.upsertAll(file.reviewLogs.map { it.toEntity() })
            dailyStatsDao.upsertAll(file.dailyStats.map { it.toEntity() })
        }
        return BackupSummary(
            books = file.books.size,
            azkar = file.azkar.size,
            progress = file.progress.size,
            reviewLogs = file.reviewLogs.size,
            dailyStats = file.dailyStats.size
        )
    }

    private fun validate(file: BackupFile) {
        requireUnique(file.books.map(BackupBook::id), "books")
        requireUnique(file.azkar.map(BackupZekr::id), "azkar")
        requireUnique(file.progress.map(BackupProgress::zekrId), "progress")
        requireUnique(file.reviewLogs.map(BackupReviewLog::id), "review logs")
        requireUnique(file.dailyStats.map(BackupDailyStats::studyDate), "daily stats")

        val bookIds = file.books.mapTo(mutableSetOf(), BackupBook::id)
        require(file.azkar.all { it.bookId in bookIds }) {
            "Backup contains azkar whose book is missing"
        }
        val zekrIds = file.azkar.mapTo(mutableSetOf(), BackupZekr::id)
        require(file.progress.all { it.zekrId in zekrIds }) {
            "Backup contains progress for a missing zekr"
        }
        require(file.reviewLogs.all { it.zekrId in zekrIds }) {
            "Backup contains reviews for a missing zekr"
        }
        require(file.azkar.all { it.repeatCount in MIN_REPEAT..MAX_REPEAT }) {
            "Backup contains an invalid repeat count"
        }
    }

    private fun requireUnique(ids: List<Any>, label: String) {
        require(ids.size == ids.toSet().size) { "Backup contains duplicate $label" }
    }

    private fun BookEntity.toBackup() = BackupBook(
        id = id,
        title = title,
        author = author,
        description = description,
        language = language,
        sourceNote = sourceNote,
        coverColor = coverColor,
        coverIcon = coverIcon,
        isBundled = isBundled,
        bundledKey = bundledKey,
        contentVersion = contentVersion,
        sortOrder = sortOrder,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun BackupBook.toEntity() = BookEntity(
        id = id,
        title = title,
        titleNormalized = ArabicNormalizer.normalizeForSearch(title),
        author = author,
        authorNormalized = ArabicNormalizer.normalizeForSearch(author.orEmpty()),
        description = description,
        descriptionNormalized = ArabicNormalizer.normalizeForSearch(description.orEmpty()),
        language = language,
        sourceNote = sourceNote,
        coverColor = coverColor,
        coverIcon = coverIcon,
        isBundled = isBundled,
        bundledKey = bundledKey,
        contentVersion = contentVersion,
        sortOrder = sortOrder,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun ZekrEntity.toBackup() = BackupZekr(
        id = id,
        bookId = bookId,
        orderIndex = orderIndex,
        arabicText = arabicText,
        translation = translation,
        explanation = explanation,
        sourceRef = sourceRef,
        repeatCount = repeatCount,
        category = category,
        audioUri = audioUri,
        audioDisplayName = audioDisplayName,
        sourceKey = sourceKey,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun BackupZekr.toEntity() = ZekrEntity(
        id = id,
        bookId = bookId,
        orderIndex = orderIndex,
        arabicText = arabicText,
        arabicTextNormalized = ArabicNormalizer.normalizeForSearch(arabicText),
        translation = translation,
        translationNormalized = ArabicNormalizer.normalizeForSearch(translation.orEmpty()),
        explanation = explanation,
        sourceRef = sourceRef,
        repeatCount = repeatCount,
        category = category,
        categoryNormalized = ArabicNormalizer.normalizeForSearch(category.orEmpty()),
        audioUri = audioUri,
        audioDisplayName = audioDisplayName,
        sourceKey = sourceKey,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun ZekrProgressEntity.toBackup() = BackupProgress(
        zekrId = zekrId,
        state = state,
        intervalDays = intervalDays,
        easeFactor = easeFactor,
        repetitions = repetitions,
        lapses = lapses,
        learningStep = learningStep,
        dueAt = dueAt,
        lastReviewedAt = lastReviewedAt,
        bestScore = bestScore,
        totalReviews = totalReviews,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun BackupProgress.toEntity() = ZekrProgressEntity(
        zekrId = zekrId,
        state = state,
        intervalDays = intervalDays,
        easeFactor = easeFactor,
        repetitions = repetitions,
        lapses = lapses,
        learningStep = learningStep,
        dueAt = dueAt,
        lastReviewedAt = lastReviewedAt,
        bestScore = bestScore,
        totalReviews = totalReviews,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun ReviewLogEntity.toBackup() = BackupReviewLog(
        id = id,
        zekrId = zekrId,
        reviewedAt = reviewedAt,
        mode = mode,
        score = score,
        grade = grade,
        durationMs = durationMs,
        stateBefore = stateBefore,
        stateAfter = stateAfter,
        intervalAfter = intervalAfter,
        easeAfter = easeAfter,
        lapsesAfter = lapsesAfter
    )

    private fun BackupReviewLog.toEntity() = ReviewLogEntity(
        id = id,
        zekrId = zekrId,
        reviewedAt = reviewedAt,
        mode = mode,
        score = score,
        grade = grade,
        transcript = null,
        durationMs = durationMs,
        stateBefore = stateBefore,
        stateAfter = stateAfter,
        intervalAfter = intervalAfter,
        easeAfter = easeAfter,
        lapsesAfter = lapsesAfter
    )

    private fun DailyStatsEntity.toBackup() = BackupDailyStats(
        studyDate = studyDate,
        newCount = newCount,
        reviewCount = reviewCount,
        minutes = minutes,
        avgScore = avgScore,
        sessions = sessions
    )

    private fun BackupDailyStats.toEntity() = DailyStatsEntity(
        studyDate = studyDate,
        newCount = newCount,
        reviewCount = reviewCount,
        minutes = minutes,
        avgScore = avgScore,
        sessions = sessions,
        updatedAt = clock.now().toEpochMilli()
    )

    private companion object {
        const val MIN_REPEAT = 1
        const val MAX_REPEAT = 10_000
    }
}
