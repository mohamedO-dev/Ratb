package com.ratb.data.mapper

import com.ratb.core.model.Book
import com.ratb.data.local.entity.BookEntity
import java.time.Instant

fun BookEntity.toDomain(): Book = Book(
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
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt)
)

fun Book.toEntity(
    titleNormalized: String,
    authorNormalized: String,
    descriptionNormalized: String
): BookEntity = BookEntity(
    id = id,
    title = title,
    titleNormalized = titleNormalized,
    author = author,
    authorNormalized = authorNormalized,
    description = description,
    descriptionNormalized = descriptionNormalized,
    language = language,
    sourceNote = sourceNote,
    coverColor = coverColor,
    coverIcon = coverIcon,
    isBundled = isBundled,
    bundledKey = bundledKey,
    contentVersion = contentVersion,
    sortOrder = sortOrder,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli()
)
