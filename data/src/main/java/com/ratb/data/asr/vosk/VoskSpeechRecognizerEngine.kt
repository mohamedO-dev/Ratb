package com.ratb.data.asr.vosk

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.ratb.core.model.AsrEngine
import com.ratb.data.asr.capture.WavPcm16Writer
import com.ratb.domain.asr.AsrError
import com.ratb.domain.asr.AsrEvent
import com.ratb.domain.asr.AsrModelRepository
import com.ratb.domain.asr.AsrSessionConfig
import com.ratb.domain.asr.AsrStartResult
import com.ratb.domain.asr.AudioLevel
import com.ratb.domain.asr.SilenceDetector
import com.ratb.domain.asr.SpeechRecognizerEngine
import com.ratb.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.vosk.Recognizer

/**
 * Vosk streaming recognition over 16 kHz mono PCM16.
 *
 * The native model is loaded off the main thread and cached for five idle
 * minutes. Capture runs on [Dispatchers.Default]; amplitude, partial results,
 * and the final transcript are published through [events]. Typed errors are
 * emitted before the matching [AsrStartResult.Failed] whenever preparation
 * fails.
 */
@Singleton
@Suppress("TooManyFunctions") // Engine lifecycle + capture pipeline in one cohesive class.
class VoskSpeechRecognizerEngine
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val modelRepository: AsrModelRepository,
    private val modelCache: VoskModelCache
) : SpeechRecognizerEngine {
    override val engine: AsrEngine = AsrEngine.VOSK

    private val eventFlow = MutableSharedFlow<AsrEvent>(
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    override val events: Flow<AsrEvent> = eventFlow.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sessionMutex = Mutex()
    private var session: Session? = null

    @Suppress("ReturnCount", "TooGenericExceptionCaught") // Native failures map to typed errors.
    override suspend fun start(config: AsrSessionConfig): AsrStartResult {
        sessionMutex.withLock {
            if (session != null) {
                emitError(AsrError.ENGINE_BUSY)
                return AsrStartResult.Failed(AsrError.ENGINE_BUSY)
            }
            if (!hasRecordPermission()) {
                emitError(AsrError.PERMISSION_DENIED)
                return AsrStartResult.Failed(AsrError.PERMISSION_DENIED)
            }

            val settings = settingsRepository.settings.first()
            val modelDirectory = modelRepository.modelPath(settings.asrModelId)
            if (modelDirectory == null) {
                emitError(AsrError.MODEL_MISSING)
                return AsrStartResult.Failed(AsrError.MODEL_MISSING)
            }

            val model = try {
                modelCache.acquire(modelDirectory)
            } catch (error: Exception) {
                emitError(AsrError.MODEL_CORRUPT, error.javaClass.simpleName)
                return AsrStartResult.Failed(AsrError.MODEL_CORRUPT)
            }

            val recognizer = try {
                Recognizer(model, config.sampleRateHz.toFloat())
            } catch (error: Exception) {
                modelCache.release(modelDirectory)
                emitError(AsrError.MODEL_CORRUPT, error.javaClass.simpleName)
                return AsrStartResult.Failed(AsrError.MODEL_CORRUPT)
            }

            val recorder = try {
                createRecorder(config)
            } catch (error: Exception) {
                recognizer.close()
                modelCache.release(modelDirectory)
                emitError(AsrError.UNAVAILABLE, error.javaClass.simpleName)
                return AsrStartResult.Failed(AsrError.UNAVAILABLE)
            }

            val newSession = Session(
                modelDirectory = modelDirectory,
                recognizer = recognizer,
                recorder = recorder,
                config = config,
                recording = createRecording(config)
            )
            session = newSession
            eventFlow.emit(AsrEvent.Ready(engine))
            newSession.job = scope.launch { runCapture(newSession) }
            return AsrStartResult.Started
        }
    }

    override suspend fun stop() {
        val active = sessionMutex.withLock { session } ?: return
        active.stopRequested = true
        // AudioRecord.read blocks until the next frame; stopping the recorder
        // unblocks it so the capture loop can finish without waiting for audio.
        runCatching { active.recorder.stop() }
        if (awaitCapture(active) == null) {
            active.cancelRequested = true
            active.job?.cancel()
        }
    }

    override suspend fun cancel() {
        val active = sessionMutex.withLock { session } ?: return
        active.cancelRequested = true
        runCatching { active.recorder.stop() }
        if (awaitCapture(active) == null) active.job?.cancel()
    }

    private suspend fun awaitCapture(active: Session): Unit? =
        withTimeoutOrNull(STOP_TIMEOUT_MILLIS) {
            active.job?.join()
            Unit
        }

    override suspend fun close() {
        cancel()
        modelCache.shutdown()
    }

    @SuppressLint("MissingPermission")
    private fun createRecorder(config: AsrSessionConfig): AudioRecord {
        val minimumBuffer = AudioRecord.getMinBufferSize(
            config.sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        check(minimumBuffer > 0) { "Unsupported capture format" }
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            config.sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minimumBuffer, config.frameSamples * BYTES_PER_SAMPLE * CAPTURE_BUFFER_FRAMES)
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            error("AudioRecord could not be initialized")
        }
        recorder.startRecording()
        if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            recorder.release()
            error("AudioRecord did not start")
        }
        return recorder
    }

    private fun createRecording(config: AsrSessionConfig): WavPcm16Writer? {
        val path = config.recordingPath ?: return null
        return runCatching {
            WavPcm16Writer(File(path), config.sampleRateHz)
        }.getOrNull()
    }

    @Suppress(
        "LongMethod",
        "CyclomaticComplexMethod",
        "NestedBlockDepth",
        "LoopWithTooManyJumpStatements",
        "TooGenericExceptionCaught"
    ) // One capture loop: read, decode, publish, endpoint.
    private suspend fun runCapture(active: Session) {
        val detector = SilenceDetector(
            speechThreshold = SilenceDetector.DEFAULT_SPEECH_THRESHOLD,
            silenceTimeoutMillis = active.config.silenceTimeoutMillis,
            maxUtteranceMillis = active.config.maxUtteranceMillis
        )
        val buffer = ShortArray(active.config.frameSamples)
        val segments = mutableListOf<String>()
        val confidences = mutableListOf<Float>()
        var lastPartial = ""
        var endedBySilence = false

        try {
            while (currentCoroutineContext().isActive && !active.cancelRequested) {
                if (active.stopRequested) break
                val read = active.recorder.read(buffer, 0, buffer.size)
                if (read < 0) {
                    // recorder.stop() from another thread surfaces as a negative
                    // read; only report it when the session was not ending.
                    if (!active.stopRequested && !active.cancelRequested) {
                        emitError(AsrError.UNAVAILABLE, "read=$read")
                    }
                    break
                }
                if (active.stopRequested) break
                if (read > 0) {
                    runCatching { active.recording?.append(buffer, read) }
                    val level = AudioLevel.normalizedFromSamples(buffer, read)
                    eventFlow.emit(AsrEvent.Amplitude(level))

                    if (active.recognizer.acceptWaveForm(buffer, read)) {
                        collectSegment(active, segments, confidences)
                    }

                    val partial = VoskResultParser.partial(active.recognizer.partialResult)
                    val combined = joinSegments(segments, partial)
                    if (combined.isNotEmpty() && combined != lastPartial) {
                        lastPartial = combined
                        eventFlow.emit(AsrEvent.Partial(combined))
                    }

                    val frameMillis = read * MILLIS_PER_SECOND / active.config.sampleRateHz
                    when (detector.onFrame(level, frameMillis)) {
                        SilenceDetector.Signal.SPEECH_ENDED -> {
                            finish(active, segments, confidences, hadSpeech = detector.hasSpeech)
                            if (active.config.continuous) {
                                resetUtterance(active, detector, segments, confidences)
                                lastPartial = ""
                            } else {
                                endedBySilence = true
                                return
                            }
                        }
                        SilenceDetector.Signal.MAX_DURATION_REACHED -> {
                            finish(active, segments, confidences, hadSpeech = detector.hasSpeech)
                            if (active.config.continuous) {
                                resetUtterance(active, detector, segments, confidences)
                                lastPartial = ""
                            } else {
                                return
                            }
                        }
                        SilenceDetector.Signal.NONE,
                        SilenceDetector.Signal.SPEECH_STARTED -> Unit
                    }
                }
            }
            if (!active.cancelRequested) {
                finish(active, segments, confidences, hadSpeech = detector.hasSpeech)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            emitError(AsrError.INTERNAL, error.javaClass.simpleName)
        } finally {
            withContext(kotlinx.coroutines.NonCancellable) {
                if (endedBySilence) eventFlow.emit(AsrEvent.SilenceTimeout)
                releaseSession(active)
            }
        }
    }

    private suspend fun finish(
        active: Session,
        segments: MutableList<String>,
        confidences: MutableList<Float>,
        hadSpeech: Boolean
    ) {
        collectSegment(active, segments, confidences)
        val text = joinSegments(segments, tail = "")
        val confidence = confidences.takeIf { it.isNotEmpty() }?.average()?.toFloat()
        when {
            text.isNotBlank() -> {
                active.recordingCompleted = true
                eventFlow.emit(AsrEvent.Final(text, confidence))
            }
            hadSpeech -> {
                active.recordingCompleted = true
                eventFlow.emit(AsrEvent.Final("", confidence))
            }
            else -> emitError(AsrError.NO_SPEECH)
        }
    }

    /**
     * Flushes the recognizer and clears per-utterance state so a continuous
     * session can keep counting without releasing the model or the microphone.
     */
    private fun resetUtterance(
        active: Session,
        detector: SilenceDetector,
        segments: MutableList<String>,
        confidences: MutableList<Float>
    ) {
        detector.reset()
        segments.clear()
        confidences.clear()
        runCatching { active.recognizer.reset() }
    }

    private fun collectSegment(
        active: Session,
        segments: MutableList<String>,
        confidences: MutableList<Float>
    ) {
        val segment = VoskResultParser.final(active.recognizer.finalResult) ?: return
        if (segment.text.isNotBlank()) segments += segment.text
        segment.confidence?.let { confidences += it }
    }

    private fun joinSegments(segments: List<String>, tail: String): String = (segments + tail)
        .map(String::trim)
        .filter(String::isNotEmpty)
        .joinToString(" ")

    private suspend fun releaseSession(active: Session) {
        runCatching { active.recorder.stop() }
        runCatching { active.recorder.release() }
        runCatching { active.recognizer.close() }
        runCatching { active.recording?.close() }
        if (active.recording != null && !active.recordingCompleted) {
            active.config.recordingPath?.let { path -> runCatching { File(path).delete() } }
        }
        runCatching { modelCache.release(active.modelDirectory) }
        sessionMutex.withLock {
            if (session === active) session = null
        }
    }

    private val AsrSessionConfig.frameSamples: Int
        get() = sampleRateHz / FRAMES_PER_SECOND

    private fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private suspend fun emitError(error: AsrError, detail: String? = null) {
        eventFlow.emit(AsrEvent.Error(error, detail))
    }

    private class Session(
        val modelDirectory: String,
        val recognizer: Recognizer,
        val recorder: AudioRecord,
        val config: AsrSessionConfig,
        val recording: WavPcm16Writer?
    ) {
        @Volatile var stopRequested: Boolean = false

        @Volatile var cancelRequested: Boolean = false

        @Volatile var recordingCompleted: Boolean = false

        var job: Job? = null
    }

    private companion object {
        const val EVENT_BUFFER = 64
        const val FRAMES_PER_SECOND = 10
        const val BYTES_PER_SAMPLE = 2
        const val CAPTURE_BUFFER_FRAMES = 4
        const val MILLIS_PER_SECOND = 1_000L
        const val STOP_TIMEOUT_MILLIS = 4_000L
    }
}
