package com.sabbeh.core.model

import java.time.Instant

/**
 * A collection of azkar. [bundledKey] is set only for books shipped with the app
 * and gives the book a stable identity across content updates and restores.
 */
data class Book(
    val id: String,
    val title: String,
    val author: String? = null,
    val description: String? = null,
    val language: String = "ar",
    val sourceNote: String? = null,
    val coverColor: Long = 0xFF0F5132,
    val coverIcon: String = "book",
    val isBundled: Boolean = false,
    val bundledKey: String? = null,
    val contentVersion: Int = 0,
    val sortOrder: Int = 0,
    val createdAt: Instant,
    val updatedAt: Instant
)
