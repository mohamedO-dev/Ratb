package com.ratb.data.mapper

import com.ratb.core.model.Zekr
import com.ratb.data.local.entity.ZekrEntity
import java.time.Instant

fun ZekrEntity.toDomain(): Zekr = Zekr(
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
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt)
)

fun Zekr.toEntity(
    arabicTextNormalized: String,
    translationNormalized: String,
    categoryNormalized: String
): ZekrEntity = ZekrEntity(
    id = id,
    bookId = bookId,
    orderIndex = orderIndex,
    arabicText = arabicText,
    arabicTextNormalized = arabicTextNormalized,
    translation = translation,
    translationNormalized = translationNormalized,
    explanation = explanation,
    sourceRef = sourceRef,
    repeatCount = repeatCount,
    category = category,
    categoryNormalized = categoryNormalized,
    audioUri = audioUri,
    audioDisplayName = audioDisplayName,
    sourceKey = sourceKey,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli()
)
