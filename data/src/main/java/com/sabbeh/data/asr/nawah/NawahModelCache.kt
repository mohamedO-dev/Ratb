package com.sabbeh.data.asr.nawah

import android.content.Context
import com.sabbeh.data.asr.IdleCloseCache
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Keeps one loaded Nawah bundle (four ONNX sessions plus the fbank graph) alive
 * between utterances and releases it after five idle minutes. Loading reads the
 * models and the fbank asset off the main thread.
 */
@Singleton
class NawahModelCache
@Inject
constructor(@param:ApplicationContext private val context: Context) {
    private val cache = IdleCloseCache<NawahModel>()

    internal suspend fun acquire(modelDirectory: String, threads: Int): NawahModel =
        cache.acquire(modelDirectory) {
            withContext(Dispatchers.IO) {
                val fbankBytes = context.assets.open(NawahModel.FBANK_ASSET).use { it.readBytes() }
                NawahModel.load(File(modelDirectory), fbankBytes, threads)
            }
        }

    suspend fun release(modelDirectory: String) {
        cache.release(modelDirectory)
    }

    suspend fun shutdown() {
        cache.shutdown()
    }
}
