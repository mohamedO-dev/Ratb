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

enum class AudioSourceKind {
    ATTACHED,
    TTS
}

sealed interface AudioSourceResult {
    data class Ready(val uri: Uri, val kind: AudioSourceKind) : AudioSourceResult

    data object MissingTtsVoice : AudioSourceResult

    data object AttachedAudioUnavailable : AudioSourceResult

    data class Failure(val cause: Throwable? = null) : AudioSourceResult
}

@Singleton
class AudioResolver
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val ttsSynthesizer: AndroidTtsSynthesizer
) {
    suspend fun resolve(zekr: Zekr): AudioSourceResult {
        val attached = zekr.audioUri?.takeIf(String::isNotBlank)
        if (attached != null) {
            val uri = attached.toUri()
            val readable = withContext(Dispatchers.IO) { canRead(uri) }
            return if (readable) {
                AudioSourceResult.Ready(uri, AudioSourceKind.ATTACHED)
            } else {
                AudioSourceResult.AttachedAudioUnavailable
            }
        }

        return when (val synthesized = ttsSynthesizer.synthesize(zekr.arabicText)) {
            is TtsSynthesisResult.Success -> AudioSourceResult.Ready(
                Uri.fromFile(synthesized.file),
                AudioSourceKind.TTS
            )
            TtsSynthesisResult.MissingArabicVoice -> AudioSourceResult.MissingTtsVoice
            is TtsSynthesisResult.Failure -> AudioSourceResult.Failure(synthesized.cause)
        }
    }

    private fun canRead(uri: Uri): Boolean = runCatching {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
            descriptor.length != 0L
        } ?: false
    }.getOrDefault(false)
}
