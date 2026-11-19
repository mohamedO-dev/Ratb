package com.sabbeh.app.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.sabbeh.domain.audio.TtsCacheKey
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed interface TtsSynthesisResult {
    data class Success(val file: File, val voiceName: String) : TtsSynthesisResult

    data object MissingArabicVoice : TtsSynthesisResult

    data class Failure(val cause: Throwable? = null) : TtsSynthesisResult
}

/**
 * Offline Arabic TTS with a file cache.
 *
 * Voice selection requires an installed, non-network Arabic voice. If the
 * device has no such voice we report [TtsSynthesisResult.MissingArabicVoice]
 * instead of silently speaking with the wrong language or sending text to a
 * network voice; the reader then guides the user to install voice data or attach
 * recorded audio.
 */
@Singleton
class AndroidTtsSynthesizer
@Inject
constructor(
    @param:ApplicationContext private val context: Context
) {
    private val mutex = Mutex()
    private val cache = TtsCacheStore(File(context.cacheDir, CACHE_DIRECTORY))
    private var engine: TextToSpeech? = null
    private var pendingId: String? = null
    private var pendingResult: CompletableDeferred<Result<Unit>>? = null

    suspend fun synthesize(text: String): TtsSynthesisResult = mutex.withLock {
        val spokenText = text.trim()
        if (spokenText.isEmpty()) {
            return@withLock TtsSynthesisResult.Failure()
        }
        if (spokenText.length > TextToSpeech.getMaxSpeechInputLength()) {
            return@withLock TtsSynthesisResult.Failure()
        }

        val tts = ensureEngine() ?: return@withLock TtsSynthesisResult.Failure()
        val voiceName =
            selectArabicVoice(tts) ?: return@withLock TtsSynthesisResult.MissingArabicVoice

        val file = cache.fileFor(TtsCacheKey.fileName(spokenText, voiceName))
        if (file.length() > 0L) {
            return@withLock TtsSynthesisResult.Success(file, voiceName)
        }

        val utteranceId = "sabbeh-${System.nanoTime()}"
        val result = CompletableDeferred<Result<Unit>>()
        synchronized(this) {
            pendingId = utteranceId
            pendingResult = result
        }

        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }
        val queued = withContext(Dispatchers.IO) {
            tts.synthesizeToFile(spokenText, params, file, utteranceId)
        }
        if (queued != TextToSpeech.SUCCESS) {
            clearPending(utteranceId)
            file.delete()
            return@withLock TtsSynthesisResult.Failure()
        }

        val completed = withTimeoutOrNull(SYNTHESIS_TIMEOUT_MS) { result.await() }
        clearPending(utteranceId)

        if (completed?.isSuccess == true && file.length() > 0L) {
            withContext(Dispatchers.IO) { cache.prune() }
            TtsSynthesisResult.Success(file, voiceName)
        } else {
            file.delete()
            TtsSynthesisResult.Failure(completed?.exceptionOrNull())
        }
    }

    private suspend fun ensureEngine(): TextToSpeech? {
        val existing = engine
        if (existing != null) return existing

        val initialized = CompletableDeferred<Int>()
        val created = TextToSpeech(context.applicationContext) { status ->
            initialized.complete(status)
        }
        val status = initialized.await()
        return if (status != TextToSpeech.SUCCESS) {
            withContext(Dispatchers.IO) { created.shutdown() }
            null
        } else {
            created.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onDone(utteranceId: String?) {
                        complete(utteranceId, Result.success(Unit))
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        complete(utteranceId, Result.failure(IllegalStateException("TTS failed")))
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        complete(
                            utteranceId,
                            Result.failure(
                                IllegalStateException("TTS failed with code $errorCode")
                            )
                        )
                    }
                }
            )
            engine = created
            created
        }
    }

    private fun selectArabicVoice(tts: TextToSpeech): String? {
        val localArabicVoices = tts.voices.orEmpty()
            .filter { voice ->
                voice.locale.language == ARABIC_LANGUAGE && !voice.isNetworkConnectionRequired
            }
        val selected = localArabicVoices.firstOrNull()
            ?.takeIf { tts.setVoice(it) == TextToSpeech.SUCCESS }
            ?: run {
                val languageResult = tts.setLanguage(Locale.forLanguageTag(ARABIC_LANGUAGE))
                if (languageResult >= TextToSpeech.LANG_AVAILABLE) tts.voice else null
            }
        return selected?.takeIf { !it.isNetworkConnectionRequired }?.name
    }

    private fun complete(utteranceId: String?, result: Result<Unit>) {
        synchronized(this) {
            if (utteranceId == pendingId) {
                pendingResult?.complete(result)
            }
        }
    }

    private fun clearPending(utteranceId: String) {
        synchronized(this) {
            if (pendingId == utteranceId) {
                pendingId = null
                pendingResult = null
            }
        }
    }

    companion object {
        private const val CACHE_DIRECTORY = "tts"
        private const val ARABIC_LANGUAGE = "ar"
        private const val SYNTHESIS_TIMEOUT_MS = 120_000L
    }
}
