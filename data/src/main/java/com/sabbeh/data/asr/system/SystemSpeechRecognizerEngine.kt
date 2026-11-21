package com.sabbeh.data.asr.system

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.sabbeh.core.model.AsrEngine
import com.sabbeh.domain.asr.AsrError
import com.sabbeh.domain.asr.AsrEvent
import com.sabbeh.domain.asr.AsrSessionConfig
import com.sabbeh.domain.asr.AsrStartResult
import com.sabbeh.domain.asr.SpeechRecognizerEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Fallback that delegates to the device's `SpeechRecognizer`.
 *
 * It needs no model download, but the system service may use the network and
 * quality varies by OEM. `EXTRA_PREFER_OFFLINE` is set as a preference, not a
 * guarantee; Settings labels this engine accordingly. Silence endpointing is
 * owned by the system implementation, so [AsrSessionConfig] limits (other than
 * the language) do not apply.
 */
@Singleton
class SystemSpeechRecognizerEngine
@Inject
constructor(
    @param:ApplicationContext private val context: Context
) : SpeechRecognizerEngine {
    override val engine: AsrEngine = AsrEngine.SYSTEM

    private val eventFlow = MutableSharedFlow<AsrEvent>(
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    override val events: Flow<AsrEvent> = eventFlow.asSharedFlow()

    private val mutex = Mutex()
    private var recognizer: SpeechRecognizer? = null

    @Volatile private var listening: Boolean = false

    @Volatile private var generation: Int = 0

    @Suppress("ReturnCount") // Each guard reports a distinct typed error.
    override suspend fun start(config: AsrSessionConfig): AsrStartResult {
        mutex.withLock {
            if (listening) {
                emitError(AsrError.ENGINE_BUSY)
                return AsrStartResult.Failed(AsrError.ENGINE_BUSY)
            }
            if (!hasRecordPermission()) {
                emitError(AsrError.PERMISSION_DENIED)
                return AsrStartResult.Failed(AsrError.PERMISSION_DENIED)
            }
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                emitError(AsrError.UNAVAILABLE)
                return AsrStartResult.Failed(AsrError.UNAVAILABLE)
            }

            val currentGeneration = ++generation
            val created = withContext(Dispatchers.Main) {
                runCatching {
                    recognizer?.destroy()
                    SpeechRecognizer.createSpeechRecognizer(context).also {
                        it.setRecognitionListener(Listener(currentGeneration))
                    }
                }
            }.getOrElse { error ->
                emitError(AsrError.UNAVAILABLE, error.javaClass.simpleName)
                return AsrStartResult.Failed(AsrError.UNAVAILABLE)
            }
            recognizer = created
            listening = true
            withContext(Dispatchers.Main) { created.startListening(intent()) }
            return AsrStartResult.Started
        }
    }

    override suspend fun stop() {
        withContext(Dispatchers.Main) { recognizer?.stopListening() }
    }

    override suspend fun cancel() {
        generation += 1
        val current = recognizer
        recognizer = null
        listening = false
        withContext(Dispatchers.Main) {
            current?.cancel()
            current?.destroy()
        }
    }

    override suspend fun close() {
        cancel()
    }

    private fun intent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE_TAG)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
    }

    @Suppress("TooManyFunctions") // RecognitionListener requires every callback.
    private inner class Listener(private val owner: Int) : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (isCurrent()) eventFlow.tryEmit(AsrEvent.Ready(engine))
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            if (!isCurrent()) return
            val level = ((rmsdB - MIN_RMS_DB) / (MAX_RMS_DB - MIN_RMS_DB)).coerceIn(0f, 1f)
            eventFlow.tryEmit(AsrEvent.Amplitude(level))
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onError(error: Int) {
            if (!isCurrent()) return
            listening = false
            eventFlow.tryEmit(AsrEvent.Error(mapError(error), "system:$error"))
        }

        override fun onResults(results: Bundle?) {
            if (!isCurrent()) return
            listening = false
            val text = results.firstResult().orEmpty()
            if (text.isBlank()) {
                eventFlow.tryEmit(AsrEvent.Error(AsrError.NO_SPEECH))
            } else {
                eventFlow.tryEmit(AsrEvent.Final(text))
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!isCurrent()) return
            partialResults.firstResult()?.takeIf(String::isNotBlank)?.let { text ->
                eventFlow.tryEmit(AsrEvent.Partial(text))
            }
        }

        private fun isCurrent(): Boolean = owner == generation

        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        private fun Bundle?.firstResult(): String? =
            this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
    }

    private fun mapError(error: Int): AsrError = when (error) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> AsrError.PERMISSION_DENIED
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> AsrError.NO_SPEECH
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> AsrError.ENGINE_BUSY
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        SpeechRecognizer.ERROR_SERVER,
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> AsrError.UNAVAILABLE
        else -> AsrError.INTERNAL
    }

    private fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun emitError(error: AsrError, detail: String? = null) {
        eventFlow.tryEmit(AsrEvent.Error(error, detail))
    }

    private companion object {
        const val EVENT_BUFFER = 64
        const val LANGUAGE_TAG = "ar"
        const val MIN_RMS_DB = -2f
        const val MAX_RMS_DB = 10f
    }
}
