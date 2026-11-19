package com.sabbeh.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "azkar",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["bookId", "orderIndex"]),
        Index(value = ["bookId", "sourceKey"], unique = true)
    ]
)
data class ZekrEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val orderIndex: Int,
    val arabicText: String,
    /**
     * Shadow column used for tashkeel-insensitive Arabic search. It is derived
     * from [arabicText] and is never shown to the user.
     */
    val arabicTextNormalized: String,
    val translation: String? = null,
    @ColumnInfo(defaultValue = "''") val translationNormalized: String = "",
    val explanation: String? = null,
    val sourceRef: String? = null,
    val repeatCount: Int = 1,
    val category: String? = null,
    @ColumnInfo(defaultValue = "''") val categoryNormalized: String = "",
    val audioUri: String? = null,
    val audioDisplayName: String? = null,
    val sourceKey: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)
