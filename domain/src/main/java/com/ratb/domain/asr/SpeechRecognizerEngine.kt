package com.ratb.domain.asr

import com.ratb.core.model.AsrEngine
import kotlinx.coroutines.flow.Flow

/**
 * Swappable on-device speech recognition engine.
 *
 * Implementations own the microphone while a session is active. [events] is a
 * hot flow shared by every collector; only events emitted after collection
 * starts are guaranteed to be seen. Transcripts must never be logged.
 *
 * A session is: [start] → (Ready, Partial*, Amplitude*, [Final] or
 * [AsrEvent.SilenceTimeout]) → [stop]/[cancel] → [close] for engine release.
 */
interface SpeechRecognizerEngine {
    val engine: AsrEngine

    val events: Flow<AsrEvent>

    /**
     * Begins listening. Emits [AsrEvent.Ready] on success and
     * [AsrEvent.Error] on failure. The returned result mirrors the event so a
     * caller can react without racing the collector.
     */
    suspend fun start(config: AsrSessionConfig = AsrSessionConfig.Default): AsrStartResult

    /** Finishes the utterance and emits a final transcript if one exists. */
    suspend fun stop()

    /** Aborts the utterance without emitting a final transcript. */
    suspend fun cancel()

    /** Releases native resources. The engine can be started again. */
    suspend fun close()
}

sealed interface AsrStartResult {
    data object Started : AsrStartResult

    data class Failed(val error: AsrError) : AsrStartResult
}

sealed interface AsrEvent {
    data class Ready(val engine: AsrEngine) : AsrEvent

    data class Partial(val text: String) : AsrEvent

    data class Final(val text: String, val confidence: Float? = null) : AsrEvent

    /** Microphone level normalized to `0f..1f`, for a level meter only. */
    data class Amplitude(val level: Float) : AsrEvent

    /** Speech ended and the session stopped because of the silence timeout. */
    data object SilenceTimeout : AsrEvent

    /**
     * [detail] is a short engine/diagnostic code, never transcript text or
     * audio content.
     */
    data class Error(val error: AsrError, val detail: String? = null) : AsrEvent
}

enum class AsrError {
    PERMISSION_DENIED,
    MODEL_MISSING,
    MODEL_CORRUPT,
    ENGINE_BUSY,
    NO_SPEECH,
    UNAVAILABLE,
    INTERNAL
}

/**
 * Utterance limits shared by every engine. The defaults follow the plan: 16 kHz
 * mono capture, 1.5 s of silence ends an utterance, and nothing longer than 90 s
 * is accepted in one pass. The shorter endpoint keeps short dhikr repetitions
 * responsive; longer pauses can still be supplied explicitly.
 */
data class AsrSessionConfig(
    val sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ,
    val silenceTimeoutMillis: Long = DEFAULT_SILENCE_TIMEOUT_MILLIS,
    val maxUtteranceMillis: Long = DEFAULT_MAX_UTTERANCE_MILLIS,
    /**
     * When set, the engine writes the captured 16 kHz mono PCM16 utterance to
     * this app-private path as a WAV file. Engines delete the file on cancel or
     * on a failed session, so only completed attempts are retained.
     */
    val recordingPath: String? = null,
    /**
     * Keeps one session, recognizer and model loaded across utterances. Silence
     * still ends the current utterance (a [AsrEvent.Final] is emitted), but the
     * engine flushes the recognizer and keeps listening instead of releasing
     * the session, so continuous recitation never reloads the model. Engines
     * that cannot keep a session open ignore this flag.
     */
    val continuous: Boolean = false
) {
    init {
        require(sampleRateHz in MIN_SAMPLE_RATE_HZ..MAX_SAMPLE_RATE_HZ) {
            "sampleRateHz must be $MIN_SAMPLE_RATE_HZ..$MAX_SAMPLE_RATE_HZ"
        }
        require(silenceTimeoutMillis in MIN_SILENCE_TIMEOUT_MILLIS..MAX_SILENCE_TIMEOUT_MILLIS) {
            "silenceTimeoutMillis must be $MIN_SILENCE_TIMEOUT_MILLIS..$MAX_SILENCE_TIMEOUT_MILLIS"
        }
        require(maxUtteranceMillis in MIN_UTTERANCE_MILLIS..MAX_UTTERANCE_MILLIS) {
            "maxUtteranceMillis must be $MIN_UTTERANCE_MILLIS..$MAX_UTTERANCE_MILLIS"
        }
        require(silenceTimeoutMillis <= maxUtteranceMillis) {
            "silenceTimeoutMillis must not exceed maxUtteranceMillis"
        }
    }

    companion object {
        const val DEFAULT_SAMPLE_RATE_HZ = 16_000
        const val MIN_SAMPLE_RATE_HZ = 8_000
        const val MAX_SAMPLE_RATE_HZ = 48_000
        const val DEFAULT_SILENCE_TIMEOUT_MILLIS = 1_500L
        const val MIN_SILENCE_TIMEOUT_MILLIS = 500L
        const val MAX_SILENCE_TIMEOUT_MILLIS = 10_000L
        const val DEFAULT_MAX_UTTERANCE_MILLIS = 90_000L
        const val MIN_UTTERANCE_MILLIS = 5_000L
        const val MAX_UTTERANCE_MILLIS = 120_000L

        val Default = AsrSessionConfig()
    }
}
