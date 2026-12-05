package com.ratb.data.mapper

import com.ratb.core.model.LearningState
import com.ratb.core.model.RecallGrade
import com.ratb.core.model.ReviewLog
import com.ratb.core.model.ReviewMode
import com.ratb.data.local.entity.ReviewLogEntity
import java.time.Instant

fun ReviewLogEntity.toDomain(): ReviewLog = ReviewLog(
    id = id,
    zekrId = zekrId,
    reviewedAt = Instant.ofEpochMilli(reviewedAt),
    mode = mode.toEnumOrDefault(ReviewMode.READ),
    score = score,
    grade = grade?.let { value -> runCatching { RecallGrade.valueOf(value) }.getOrNull() },
    transcript = transcript,
    durationMs = durationMs,
    stateBefore = stateBefore.toEnumOrDefault(LearningState.NEW),
    stateAfter = stateAfter.toEnumOrDefault(LearningState.NEW),
    intervalAfter = intervalAfter,
    easeAfter = easeAfter,
    lapsesAfter = lapsesAfter
)

fun ReviewLog.toEntity(): ReviewLogEntity = ReviewLogEntity(
    id = id,
    zekrId = zekrId,
    reviewedAt = reviewedAt.toEpochMilli(),
    mode = mode.name,
    score = score,
    grade = grade?.name,
    transcript = transcript,
    durationMs = durationMs,
    stateBefore = stateBefore.name,
    stateAfter = stateAfter.name,
    intervalAfter = intervalAfter,
    easeAfter = easeAfter,
    lapsesAfter = lapsesAfter
)
