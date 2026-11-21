package com.sabbeh.data.asr.whisper

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.sabbeh.core.model.AsrEngine
import com.sabbeh.data.asr.capture.PcmBuffer
import com.sabbeh.data.asr.capture.WavPcm16Writer
import com.sabbeh.domain.asr.AsrError
import com.sabbeh.domain.asr.AsrEvent
import com.sabbeh.domain.asr.AsrModelRepository
import com.sabbeh.domain.asr.AsrSessionConfig
import com.sabbeh.domain.asr.AsrStartResult
import com.sabbeh.domain.asr.AudioLevel
import com.sabbeh.domain.asr.SilenceDetector
import com.sabbeh.domain.asr.SpeechRecognizerEngine
import com.sabbeh.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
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

/**
 * whisper.cpp recognition over 16 kHz mono PCM16.
 *
 * whisper is not a streaming decoder, so capture runs continuously and a
 * throttled background decode publishes partial transcripts. The final decode
 * runs once on the whole utterance and is what recite mode matches. Only one
 * native decode touches a context at a time.
 */
@Singleton
@Suppress("TooManyFunctions") // Engine lifecycle + capture pipeline in one cohesive class.
class WhisperSpeechRecognizerEngine
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val modelRepository: AsrModelRepository,
    private val modelCache: WhisperModelCache
) : SpeechRecognizerEngine {
    override val engine: AsrEngine = AsrEngine.WHISPER

    private val eventFlow = MutableSharedFlow<AsrEvent>(
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    override val events: Flow<AsrEvent> = eventFlow.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sessionMutex = Mutex()
    private val decodeMutex = Mutex()

    @Volatile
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
            val modelPath = modelRepository.modelPath(settings.asrModelId)
            if (modelPath == null || !File(modelPath).isFile) {
                emitError(AsrError.MODEL_MISSING)
                return AsrStartResult.Failed(AsrError.MODEL_MISSING)
            }

            val whisperContext = try {
                modelCache.acquire(modelPath)
            } catch (error: WhisperUnavailableException) {
                emitError(AsrError.UNAVAILABLE, error.javaClass.simpleName)
                return AsrStartResult.Failed(AsrError.UNAVAILABLE)
            } catch (error: Exception) {
                emitError(AsrError.MODEL_CORRUPT, error.javaClass.simpleName)
                return AsrStartResult.Failed(AsrError.MODEL_CORRUPT)
            }

            val recorder = try {
                createRecorder(config)
            } catch (error: Exception) {
                modelCache.release(modelPath)
                emitError(AsrError.UNAVAILABLE, error.javaClass.simpleName)
                return AsrStartResult.Failed(AsrError.UNAVAILABLE)
            }

            val newSession = Session(
                modelPath = modelPath,
                whisperContext = whisperContext,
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
        // unblocks it so the capture loop can reach its final decode.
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
    ) // One capture loop: read, record, publish, schedule partials, endpoint.
    private suspend fun runCapture(active: Session) {
        val detector = SilenceDetector(
            speechThreshold = SilenceDetector.DEFAULT_SPEECH_THRESHOLD,
            silenceTimeoutMillis = active.config.silenceTimeoutMillis,
            maxUtteranceMillis = active.config.maxUtteranceMillis
        )
        val buffer = ShortArray(active.config.frameSamples)
        val pcm = PcmBuffer()
        var lastPartialAt = 0L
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
                    pcm.append(buffer, read)
                    runCatching { active.recording?.append(buffer, read) }

                    val level = AudioLevel.normalizedFromSamples(buffer, read)
                    eventFlow.emit(AsrEvent.Amplitude(level))

                    val now = SystemClock.elapsedRealtime()
                    if (now - lastPartialAt >= PARTIAL_INTERVAL_MILLIS &&
                        pcm.durationMillis(active.config.sampleRateHz) >= PARTIAL_MIN_MILLIS &&
                        active.partialJob?.isActive != true
                    ) {
                        lastPartialAt = now
                        val snapshot = pcm.tail(
                            MAX_PARTIAL_WINDOW_MILLIS,
                            active.config.sampleRateHz
                        )
                        active.partialJob = scope.launch { publishPartial(active, snapshot) }
                    }

                    val frameMillis = read * MILLIS_PER_SECOND / active.config.sampleRateHz
                    when (detector.onFrame(level, frameMillis)) {
                        SilenceDetector.Signal.SPEECH_ENDED -> {
                            endedBySilence = true
                            finish(active, pcm, hadSpeech = detector.hasSpeech)
                            return
                        }
                        SilenceDetector.Signal.MAX_DURATION_REACHED -> {
                            finish(active, pcm, hadSpeech = detector.hasSpeech)
                            return
                        }
                        SilenceDetector.Signal.NONE,
                        SilenceDetector.Signal.SPEECH_STARTED -> Unit
                    }
                }
            }
            if (!active.cancelRequested) {
                finish(active, pcm, hadSpeech = detector.hasSpeech)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            emitError(AsrError.INTERNAL, error.javaClass.simpleName)
        } finally {
            withContext(NonCancellable) {
                if (endedBySilence) eventFlow.emit(AsrEvent.SilenceTimeout)
                releaseSession(active)
            }
        }
    }

    private suspend fun finish(active: Session, pcm: PcmBuffer, hadSpeech: Boolean) {
        active.partialJob?.cancelAndJoin()
        active.partialJob = null
        if (active.cancelRequested) return

        val text = if (pcm.isEmpty) {
            ""
        } else {
            decode(active, pcm.snapshot())
        }
        if (text == null) {
            emitError(AsrError.INTERNAL, "decode")
            return
        }

        when {
            text.isNotBlank() -> {
                active.recordingCompleted = true
                eventFlow.emit(AsrEvent.Final(text))
            }
            hadSpeech -> {
                active.recordingCompleted = true
                eventFlow.emit(AsrEvent.Final(""))
            }
            else -> emitError(AsrError.NO_SPEECH)
        }
    }

    private suspend fun publishPartial(active: Session, snapshot: ShortArray) {
        val text = decode(active, snapshot) ?: return
        if (text.isBlank() || active.cancelRequested || session !== active) return
        if (text != active.lastPartial) {
            active.lastPartial = text
            eventFlow.emit(AsrEvent.Partial(text))
        }
    }

    private suspend fun decode(active: Session, pcm: ShortArray): String? =
        withContext(Dispatchers.Default) {
            decodeMutex.withLock {
                runCatching {
                    active.whisperContext.transcribe(
                        pcm = pcm,
                        beamSize = BEAM_SIZE,
                        threads = decodeThreads()
                    )
                }.getOrNull()
            }
        }

    private suspend fun releaseSession(active: Session) {
        runCatching { active.recorder.stop() }
        runCatching { active.recorder.release() }
        runCatching { active.recording?.close() }
        if (active.recording != null && !active.recordingCompleted) {
            active.config.recordingPath?.let { path -> runCatching { File(path).delete() } }
        }
        runCatching { modelCache.release(active.modelPath) }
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

    private fun decodeThreads(): Int =
        Runtime.getRuntime().availableProcessors().coerceIn(1, WhisperModelCache.DEFAULT_THREADS)

    private class Session(
        val modelPath: String,
        val whisperContext: WhisperContext,
        val recorder: AudioRecord,
        val config: AsrSessionConfig,
        val recording: WavPcm16Writer?
    ) {
        @Volatile var stopRequested: Boolean = false

        @Volatile var cancelRequested: Boolean = false

        @Volatile var recordingCompleted: Boolean = false

        @Volatile var lastPartial: String = ""

        @Volatile var partialJob: Job? = null

        var job: Job? = null
    }

    private companion object {
        const val EVENT_BUFFER = 64
        const val FRAMES_PER_SECOND = 10
        const val BYTES_PER_SAMPLE = 2
        const val CAPTURE_BUFFER_FRAMES = 4
        const val MILLIS_PER_SECOND = 1_000L
        const val BEAM_SIZE = 5
        const val PARTIAL_INTERVAL_MILLIS = 1_200L
        const val PARTIAL_MIN_MILLIS = 800L
        const val MAX_PARTIAL_WINDOW_MILLIS = 15_000L
        const val STOP_TIMEOUT_MILLIS = 4_000L
    }
}
