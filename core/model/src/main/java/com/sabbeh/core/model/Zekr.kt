package com.sabbeh.core.model

import java.time.Instant

data class Zekr(
    val id: String,
    val bookId: String,
    val orderIndex: Int,
    val arabicText: String,
    val translation: String? = null,
    val explanation: String? = null,
    val sourceRef: String? = null,
    val repeatCount: Int = 1,
    val category: String? = null,
    val audioUri: String? = null,
    val audioDisplayName: String? = null,
    val sourceKey: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant
)
