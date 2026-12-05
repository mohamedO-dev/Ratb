package com.ratb.domain.content

interface BundledContentSeeder {
    suspend fun seedIfNeeded()
}
