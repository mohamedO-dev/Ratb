package com.sabbeh.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "books",
    indices = [
        Index(value = ["bundledKey"], unique = true),
        Index(value = ["sortOrder"])
    ]
)
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(defaultValue = "''") val titleNormalized: String = "",
    val author: String? = null,
    @ColumnInfo(defaultValue = "''") val authorNormalized: String = "",
    val description: String? = null,
    @ColumnInfo(defaultValue = "''") val descriptionNormalized: String = "",
    val language: String = "ar",
    val sourceNote: String? = null,
    val coverColor: Long = 0xFF0F5132,
    val coverIcon: String = "book",
    val isBundled: Boolean = false,
    val bundledKey: String? = null,
    val contentVersion: Int = 0,
    val sortOrder: Int = 0,
    val createdAt: Long,
    val updatedAt: Long
)
