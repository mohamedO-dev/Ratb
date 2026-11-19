package com.sabbeh.data.mapper

import com.sabbeh.core.model.Book
import com.sabbeh.data.local.entity.BookEntity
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

fun Book.toEntity(): BookEntity = BookEntity(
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
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli()
)
