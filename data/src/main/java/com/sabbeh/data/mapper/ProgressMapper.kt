package com.sabbeh.data.mapper

import com.sabbeh.core.model.LearningState
import com.sabbeh.core.model.ZekrProgress
import com.sabbeh.data.local.entity.ZekrProgressEntity
import java.time.Instant

fun ZekrProgressEntity.toDomain(): ZekrProgress = ZekrProgress(
    zekrId = zekrId,
    state = state.toEnumOrDefault(LearningState.NEW),
    intervalDays = intervalDays,
    easeFactor = easeFactor,
    repetitions = repetitions,
    lapses = lapses,
    learningStep = learningStep,
    dueAt = Instant.ofEpochMilli(dueAt),
    lastReviewedAt = lastReviewedAt?.let(Instant::ofEpochMilli),
    bestScore = bestScore,
    totalReviews = totalReviews,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt)
)

fun ZekrProgress.toEntity(): ZekrProgressEntity = ZekrProgressEntity(
    zekrId = zekrId,
    state = state.name,
    intervalDays = intervalDays,
    easeFactor = easeFactor,
    repetitions = repetitions,
    lapses = lapses,
    learningStep = learningStep,
    dueAt = dueAt.toEpochMilli(),
    lastReviewedAt = lastReviewedAt?.toEpochMilli(),
    bestScore = bestScore,
    totalReviews = totalReviews,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli()
)
