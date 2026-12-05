package com.ratb.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Embedded
import com.ratb.data.local.entity.BookEntity

data class BookWithZekrCount(
    @Embedded val book: BookEntity,
    @ColumnInfo(name = "zekrCount") val zekrCount: Int
)
