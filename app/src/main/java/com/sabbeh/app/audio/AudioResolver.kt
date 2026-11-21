package com.sabbeh.app.audio

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import com.sabbeh.core.model.Zekr
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface AudioSourceResult {
    data class Ready(val uri: Uri) : AudioSourceResult

    data object NoAudioAttached : AudioSourceResult

    data object AttachedAudioUnavailable : AudioSourceResult

    data class Failure(val cause: Throwable? = null) : AudioSourceResult
}

/**
 * Resolves the recording attached to a zekr. Only user-attached audio is
 * played; the reader never synthesizes speech.
 */
@Singleton
class AudioResolver
@Inject
constructor(@param:ApplicationContext private val context: Context) {
    suspend fun resolve(zekr: Zekr): AudioSourceResult {
        val attached = zekr.audioUri?.takeIf(String::isNotBlank)
            ?: return AudioSourceResult.NoAudioAttached
        val uri = attached.toUri()
        val readable = withContext(Dispatchers.IO) { canRead(uri) }
        return if (readable) {
            AudioSourceResult.Ready(uri)
        } else {
            AudioSourceResult.AttachedAudioUnavailable
        }
    }

    private fun canRead(uri: Uri): Boolean = runCatching {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
            descriptor.length != 0L
        } ?: false
    }.getOrDefault(false)
}
