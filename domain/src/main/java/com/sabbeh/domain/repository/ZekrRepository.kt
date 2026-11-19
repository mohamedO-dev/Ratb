package com.sabbeh.domain.repository

import com.sabbeh.core.model.Zekr
import kotlinx.coroutines.flow.Flow

interface ZekrRepository {
    fun observeZekrs(bookId: String): Flow<List<Zekr>>

    fun observeZekr(zekrId: String): Flow<Zekr?>

    fun searchZekrs(normalizedQuery: String): Flow<List<Zekr>>

    suspend fun getZekr(zekrId: String): Zekr?

    suspend fun upsertZekr(zekr: Zekr)

    suspend fun deleteZekr(zekrId: String)

    suspend fun reorderZekrs(bookId: String, orderedZekrIds: List<String>)
}
