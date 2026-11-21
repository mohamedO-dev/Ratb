package com.sabbeh.data.asr.whisper

import com.sabbeh.data.asr.IdleCloseCache
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Caches loaded whisper contexts for five idle minutes. The small q5_1 model is
 * ~181 MB on disk and several hundred MB in memory, so it must not stay loaded
 * when the user leaves recite mode.
 */
@Singleton
class WhisperModelCache
@Inject
constructor() {
    private val cache = IdleCloseCache<WhisperContext>()

    internal suspend fun acquire(modelPath: String): WhisperContext = cache.acquire(modelPath) {
        withContext(Dispatchers.IO) {
            val pointer = try {
                WhisperNative.initContext(modelPath, DEFAULT_THREADS)
            } catch (error: UnsatisfiedLinkError) {
                throw WhisperUnavailableException(error)
            }
            check(pointer != 0L) { "whisper.cpp could not load the model" }
            WhisperContext(pointer)
        }
    }

    internal suspend fun release(modelPath: String) {
        cache.release(modelPath)
    }

    suspend fun shutdown() {
        cache.shutdown()
    }

    internal suspend fun cachedCount(): Int = cache.cachedCount()

    companion object {
        const val DEFAULT_THREADS = 4
    }
}

/** The APK was built without the whisper JNI library for this ABI. */
class WhisperUnavailableException(cause: Throwable) :
    IllegalStateException("whisper.cpp native library is unavailable", cause)
