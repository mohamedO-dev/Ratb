package com.sabbeh.data.asr.vosk

import com.sabbeh.data.asr.IdleCloseCache
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.vosk.Model

@Singleton
class VoskModelCache
@Inject
constructor() {
    private val cache = IdleCloseCache<Model>()

    suspend fun acquire(modelDirectory: String): Model = cache.acquire(modelDirectory) {
        withContext(Dispatchers.IO) { Model(modelDirectory) }
    }

    suspend fun release(modelDirectory: String) {
        cache.release(modelDirectory)
    }

    suspend fun shutdown() {
        cache.shutdown()
    }
}
