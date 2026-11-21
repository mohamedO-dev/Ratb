package com.sabbeh.data.asr

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps an expensive, [AutoCloseable] value alive between uses and closes it after
 * [idleTimeoutMillis] with no references. The Vosk model is hundreds of
 * megabytes; reloading it for every utterance is slow, but holding it forever
 * starves low-RAM phones. Concurrent users share one load and delay the release.
 */
class IdleCloseCache<T : AutoCloseable>(
    private val idleTimeoutMillis: Long = DEFAULT_IDLE_TIMEOUT_MILLIS,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private class Entry<T : AutoCloseable>(val value: T, var references: Int, var closeJob: Job?)

    private val mutex = Mutex()
    private val entries = mutableMapOf<String, Entry<T>>()
    private var closed = false

    suspend fun acquire(key: String, load: suspend () -> T): T = mutex.withLock {
        check(!closed) { "Cache is closed" }
        val existing = entries[key]
        if (existing != null) {
            existing.closeJob?.cancel()
            existing.closeJob = null
            existing.references += 1
            existing.value
        } else {
            val value = load()
            entries[key] = Entry(value, references = 1, closeJob = null)
            value
        }
    }

    suspend fun release(key: String) {
        mutex.withLock {
            val entry = entries[key] ?: return
            entry.references = (entry.references - 1).coerceAtLeast(0)
            if (entry.references > 0 || entry.closeJob != null) return
            entry.closeJob = scope.launch {
                delay(idleTimeoutMillis)
                mutex.withLock {
                    if (entries[key] === entry && entry.references == 0) {
                        entries.remove(key)
                        entry.value.close()
                    }
                }
            }
        }
    }

    suspend fun shutdown() {
        val values = mutex.withLock {
            closed = true
            entries.values.forEach { it.closeJob?.cancel() }
            val current = entries.values.map { it.value }
            entries.clear()
            current
        }
        values.forEach { runCatching { it.close() } }
    }

    internal suspend fun cachedCount(): Int = mutex.withLock { entries.size }

    companion object {
        const val DEFAULT_IDLE_TIMEOUT_MILLIS = 5 * 60 * 1000L
    }
}
