package com.ratb.data.asr.nawah

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Process
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.ratb.core.model.AsrEngine
import com.ratb.data.asr.capture.PcmBuffer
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
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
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
 * Nawah-ASR-60M recognition over 16 kHz mono PCM16.
 *
 * The capture pipeline is shared by the on-device engines: a continuous loop
 * publishes partial transcripts every ~300 ms from the last few seconds of
 * speech, and a final decode runs once on the whole utterance. When the last
 * partial already covered a short utterance, it is reused instead of paying for
 * a second encoder pass. Only one Nawah decode touches a session at a time.
 *
 * Continuous sessions (the tasbih counter) never release the model or the mic,
 * and long recitation is decoded in [CONTINUOUS_SEGMENT_MILLIS] segments so the
 * partial window never slides past repetitions the counter has not seen yet.
 *
 * Never logs transcripts: transcripts are only emitted through the event flow.
 */
@Singleton
@Suppress("TooManyFunctions") // Engine lifecycle + capture pipeline in one cohesive class.
class NawahSpeechRecognizerEngine
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val modelRepository: AsrModelRepository,
    private val modelCache: NawahModelCache
) : SpeechRecognizerEngine {
    override val engine: AsrEngine = AsrEngine.NAWAH

    private val eventFlow = MutableSharedFlow<AsrEvent>(
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    override val events: Flow<AsrEvent> = eventFlow.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sessionMutex = Mutex()
    private val decodeMutex = Mutex()

    /**
     * Capture owns a dedicated high-priority thread so a busy ONNX worker pool
     * cannot starve `AudioRecord.read` and drop samples. Decode stays on its own
     * thread and ONNX still parallelises inside each graph.
     */
    private val captureDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(
            {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                runnable.run()
            },
            CAPTURE_THREAD_NAME
        )
    }.asCoroutineDispatcher()

    private val decodeDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(
            {
                Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT)
                runnable.run()
            },
            DECODE_THREAD_NAME
        )
    }.asCoroutineDispatcher()

    /** Leave one core for capture and the UI; ONNX sessions are shared. */
    private val decodeThreads = (Runtime.getRuntime().availableProcessors() - 1)
        .coerceIn(1, MAX_DECODE_THREADS)

    @Volatile
    private var session: Session? = null

    @Suppress("ReturnCount", "TooGenericExceptionCaught") // Engine failures map to typed errors.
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

            // Nawah is trained on 16 kHz fbank features; no resampling is attempted.
            if (config.sampleRateHz != NawahConfig.EXPECTED_SAMPLE_RATE) {
                emitError(AsrError.UNAVAILABLE, "sampleRate=${config.sampleRateHz}")
                return AsrStartResult.Failed(AsrError.UNAVAILABLE)
            }

            val settings = settingsRepository.settings.first()
            val modelPath = modelRepository.modelPath(settings.asrModelId)
            if (modelPath == null || !File(modelPath).isDirectory) {
                emitError(AsrError.MODEL_MISSING)
                return AsrStartResult.Failed(AsrError.MODEL_MISSING)
            }

            val nawahModel = try {
                modelCache.acquire(modelPath, decodeThreads)
            } catch (error: NawahUnavailableException) {
                emitError(AsrError.UNAVAILABLE, error.javaClass.simpleName)
                return AsrStartResult.Failed(AsrError.UNAVAILABLE)
            } catch (error: Exception) {
                emitError(AsrError.MODEL_CORRUPT, error.javaClass.simpleName)
                return AsrStartResult.Failed(AsrError.MODEL_CORRUPT)
            }

            val capture = try {
                openCapture(config, settings.asrMicDeviceId)
            } catch (error: Exception) {
                modelCache.release(modelPath)
                emitError(AsrError.UNAVAILABLE, error.javaClass.simpleName)
                return AsrStartResult.Failed(AsrError.UNAVAILABLE)
            }

            val newSession = Session(
                modelPath = modelPath,
                nawahContext = nawahModel,
                recorder = capture.recorder,
                scoActive = capture.scoActive,
                config = config,
                recording = createRecording(config)
            )
            session = newSession
            eventFlow.emit(AsrEvent.Ready(engine))
            newSession.job = scope.launch(captureDispatcher) { runCapture(newSession) }
            return AsrStartResult.Started
        }
    }

    override suspend fun stop() {
        val active = sessionMutex.withLock { session } ?: return
        active.stopRequested = true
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
        captureDispatcher.close()
        decodeDispatcher.close()
    }

    /**
     * A Bluetooth headset only delivers audio once SCO is routed, which Android
     * does not do on its own: `startBluetoothSco` (Android 11 and lower) or the
     * communication device (Android 12+) has to be set before recording starts.
     */
    @Suppress("TooGenericExceptionCaught") // A failed recorder must release SCO again.
    private suspend fun openCapture(
        config: AsrSessionConfig,
        micDeviceId: Int
    ): Capture = withContext(Dispatchers.IO) {
        val audioManager = context.getSystemService(AudioManager::class.java)
        val preferred = preferredMicrophone(micDeviceId)
        val scoActive = preferred?.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO &&
            startBluetoothSco(audioManager, preferred)
        try {
            Capture(createRecorder(config, preferred), scoActive)
        } catch (error: Exception) {
            if (scoActive) stopBluetoothSco(audioManager)
            throw error
        }
    }

    private fun startBluetoothSco(audioManager: AudioManager?, device: AudioDeviceInfo): Boolean =
        when {
            audioManager == null -> false
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                audioManager.setCommunicationDevice(device)
            else -> legacyStartBluetoothSco(audioManager)
        }

    @Suppress("DEPRECATION")
    private fun legacyStartBluetoothSco(audioManager: AudioManager): Boolean {
        audioManager.startBluetoothSco()
        audioManager.isBluetoothScoOn = true
        val deadline = SystemClock.elapsedRealtime() + SCO_TIMEOUT_MILLIS
        while (SystemClock.elapsedRealtime() < deadline) {
            if (audioManager.isBluetoothScoOn) return true
            Thread.sleep(SCO_POLL_MILLIS)
        }
        return audioManager.isBluetoothScoOn
    }

    private fun stopBluetoothSco(audioManager: AudioManager?) {
        if (audioManager == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        } else {
            legacyStopBluetoothSco(audioManager)
        }
    }

    @Suppress("DEPRECATION")
    private fun legacyStopBluetoothSco(audioManager: AudioManager) {
        audioManager.stopBluetoothSco()
        audioManager.isBluetoothScoOn = false
    }

    @SuppressLint("MissingPermission")
    private fun createRecorder(config: AsrSessionConfig, preferred: AudioDeviceInfo?): AudioRecord {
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
        // A device that has since been unplugged simply leaves the default
        // routing in place; AudioRecord reports failure through its return value.
        preferred?.let(recorder::setPreferredDevice)
        recorder.startRecording()
        if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            recorder.release()
            error("AudioRecord did not start")
        }
        return recorder
    }

    private fun preferredMicrophone(deviceId: Int): AudioDeviceInfo? {
        if (deviceId < 0) return null
        val audioManager = context.getSystemService(AudioManager::class.java)
        return audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS)
            ?.firstOrNull { device -> device.id == deviceId }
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
            maxUtteranceMillis = active.config.segmentMillis
        )
        val buffer = ShortArray(active.config.frameSamples)
        val pcm = PcmBuffer()
        var lastPartialAt = 0L
        var endedBySilence = false
        var lastSpeechSampleCount = 0

        try {
            while (currentCoroutineContext().isActive && !active.cancelRequested) {
                if (active.stopRequested) break
                val read = active.recorder.read(buffer, 0, buffer.size)
                if (read < 0) {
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
                    val frameMillis = read * MILLIS_PER_SECOND / active.config.sampleRateHz
                    val signal = detector.onFrame(level, frameMillis)
                    if (detector.hasSpeech && detector.trailingSilenceMillis == 0L) {
                        lastSpeechSampleCount = pcm.size
                    }

                    when (signal) {
                        SilenceDetector.Signal.SPEECH_ENDED -> {
                            finish(
                                active = active,
                                pcm = pcm,
                                hadSpeech = detector.hasSpeech,
                                allowPartialReuse = true,
                                lastSpeechSampleCount = lastSpeechSampleCount
                            )
                            if (active.config.continuous) {
                                resetUtterance(active, pcm, detector)
                                lastPartialAt = 0
                                lastSpeechSampleCount = 0
                            } else {
                                endedBySilence = true
                                return
                            }
                        }
                        SilenceDetector.Signal.MAX_DURATION_REACHED -> {
                            finish(
                                active = active,
                                pcm = pcm,
                                hadSpeech = detector.hasSpeech,
                                allowPartialReuse = false,
                                lastSpeechSampleCount = lastSpeechSampleCount
                            )
                            if (active.config.continuous) {
                                resetUtterance(active, pcm, detector)
                                lastPartialAt = 0
                                lastSpeechSampleCount = 0
                            } else {
                                return
                            }
                        }
                        SilenceDetector.Signal.NONE,
                        SilenceDetector.Signal.SPEECH_STARTED -> Unit
                    }

                    // Only decode partials while the VAD is inside an active
                    // speech run. Trailing silence would otherwise burn a full
                    // encoder pass for text that cannot change.
                    if (shouldPublishPartial(active, pcm, detector, now, lastPartialAt)) {
                        lastPartialAt = now
                        val snapshot = pcm.tail(
                            active.config.partialWindowMillis,
                            active.config.sampleRateHz
                        )
                        val sampleCount = pcm.size
                        active.partialJob = scope.launch {
                            publishPartial(active, snapshot, sampleCount)
                        }
                    }
                }
            }
            if (!active.cancelRequested) {
                finish(
                    active = active,
                    pcm = pcm,
                    hadSpeech = detector.hasSpeech,
                    allowPartialReuse = false,
                    lastSpeechSampleCount = lastSpeechSampleCount
                )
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

    private suspend fun finish(
        active: Session,
        pcm: PcmBuffer,
        hadSpeech: Boolean,
        allowPartialReuse: Boolean,
        lastSpeechSampleCount: Int
    ) {
        active.partialJob?.cancelAndJoin()
        active.partialJob = null
        if (active.cancelRequested) return

        val reusedPartial = allowPartialReuse &&
            canReusePartial(active, pcm, lastSpeechSampleCount)
        val decoded = when {
            pcm.isEmpty -> ""
            reusedPartial -> active.lastPartial
            else -> decode(active, pcm.snapshot())
        }
        val text = if (shouldUsePartialFallback(active, pcm, decoded)) {
            active.lastPartial
        } else {
            decoded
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

    /**
     * The last partial is a safe final when it covered the whole (short)
     * utterance and no speech arrived after it. The one-frame allowance covers
     * the frame that triggered the partial schedule.
     */
    private fun canReusePartial(
        active: Session,
        pcm: PcmBuffer,
        lastSpeechSampleCount: Int
    ): Boolean = hasUsablePartial(active) &&
        isShortUtterance(active, pcm) &&
        partialCoversSpeechEnd(active, lastSpeechSampleCount)

    private fun shouldUsePartialFallback(
        active: Session,
        pcm: PcmBuffer,
        decoded: String?
    ): Boolean = isBlankDecode(decoded) &&
        active.lastPartial.isNotBlank() &&
        isShortUtterance(active, pcm)

    private fun hasUsablePartial(active: Session): Boolean =
        active.lastPartial.isNotBlank() && active.lastPartialSampleCount > 0

    private fun partialCoversSpeechEnd(active: Session, lastSpeechSampleCount: Int): Boolean =
        (lastSpeechSampleCount - active.lastPartialSampleCount) in 0..active.config.frameSamples

    private fun isBlankDecode(decoded: String?): Boolean = decoded != null && decoded.isBlank()

    private fun isShortUtterance(active: Session, pcm: PcmBuffer): Boolean =
        pcm.durationMillis(active.config.sampleRateHz) <= MAX_PARTIAL_WINDOW_MILLIS

    /**
     * Drops the audio and decoded text of the finished utterance so a continuous
     * session can reuse the loaded model for the next dhikr.
     */
    private fun resetUtterance(active: Session, pcm: PcmBuffer, detector: SilenceDetector) {
        active.partialJob?.cancel()
        active.partialJob = null
        pcm.clear()
        active.lastPartial = ""
        active.lastPartialSampleCount = 0
        detector.reset()
    }

    private fun shouldPublishPartial(
        active: Session,
        pcm: PcmBuffer,
        detector: SilenceDetector,
        now: Long,
        lastPartialAt: Long
    ): Boolean = isActiveSpeech(detector) && isPartialDue(active, pcm, now, lastPartialAt)

    private fun isPartialDue(
        active: Session,
        pcm: PcmBuffer,
        now: Long,
        lastPartialAt: Long
    ): Boolean = now - lastPartialAt >= PARTIAL_INTERVAL_MILLIS &&
        pcm.durationMillis(active.config.sampleRateHz) >= PARTIAL_MIN_MILLIS &&
        active.partialJob?.isActive != true

    private fun isActiveSpeech(detector: SilenceDetector): Boolean =
        detector.hasSpeech && detector.trailingSilenceMillis == 0L

    private suspend fun publishPartial(active: Session, snapshot: ShortArray, sampleCount: Int) {
        val text = decode(active, snapshot) ?: return
        if (text.isBlank() || active.cancelRequested || session !== active) return
        active.lastPartialSampleCount = sampleCount
        if (text != active.lastPartial) {
            active.lastPartial = text
            eventFlow.emit(AsrEvent.Partial(text))
        }
    }

    private suspend fun decode(active: Session, pcm: ShortArray): String? =
        withContext(decodeDispatcher) {
            decodeMutex.withLock {
                runCatching {
                    val chunks = NawahAudioChunks.split(pcm, active.config.sampleRateHz)
                    if (chunks.size == 1) {
                        active.nawahContext.transcribe(pcm = chunks[0])
                    } else {
                        NawahAudioChunks.merge(
                            chunks.map { chunk -> active.nawahContext.transcribe(pcm = chunk) }
                        )
                    }
                }.getOrNull()
            }
        }

    private suspend fun releaseSession(active: Session) {
        runCatching { active.recorder.stop() }
        runCatching { active.recorder.release() }
        if (active.scoActive) {
            stopBluetoothSco(context.getSystemService(AudioManager::class.java))
        }
        runCatching { active.recording?.close() }
        if (active.recording != null && !active.recordingCompleted) {
            active.config.recordingPath?.let { path -> runCatching { File(path).delete() } }
        }
        modelCache.release(active.modelPath)
        sessionMutex.withLock {
            if (session === active) session = null
        }
    }

    private suspend fun emitError(error: AsrError, detail: String? = null) {
        eventFlow.emit(AsrEvent.Error(error, detail))
    }

    private val AsrSessionConfig.frameSamples: Int
        get() = sampleRateHz / FRAMES_PER_SECOND

    /**
     * A continuous session is cut into segments so each final decode covers all
     * the repetitions it contains; otherwise the live partial window would slide
     * past audio that was never decoded as part of a final.
     */
    private val AsrSessionConfig.segmentMillis: Long
        get() = if (continuous) {
            minOf(maxUtteranceMillis, CONTINUOUS_SEGMENT_MILLIS)
        } else {
            maxUtteranceMillis
        }

    /** Wide enough for several dhikr repetitions while the user keeps reciting. */
    private val AsrSessionConfig.partialWindowMillis: Long
        get() = if (continuous) CONTINUOUS_PARTIAL_WINDOW_MILLIS else MAX_PARTIAL_WINDOW_MILLIS

    @SuppressLint("MissingPermission")
    private fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private class Capture(val recorder: AudioRecord, val scoActive: Boolean)

    private class Session(
        val modelPath: String,
        val nawahContext: NawahModel,
        val recorder: AudioRecord,
        val scoActive: Boolean,
        val config: AsrSessionConfig,
        val recording: WavPcm16Writer?
    ) {
        @Volatile var stopRequested: Boolean = false

        @Volatile var cancelRequested: Boolean = false

        @Volatile var recordingCompleted: Boolean = false

        @Volatile var lastPartial: String = ""

        @Volatile var lastPartialSampleCount: Int = 0

        @Volatile var partialJob: Job? = null

        var job: Job? = null
    }

    private companion object {
        const val EVENT_BUFFER = 64
        const val FRAMES_PER_SECOND = 10
        const val BYTES_PER_SAMPLE = 2

        /** One second of slack: capture pauses while a final decode runs. */
        const val CAPTURE_BUFFER_FRAMES = 10

        const val MILLIS_PER_SECOND = 1_000L
        const val PARTIAL_INTERVAL_MILLIS = 300L
        const val PARTIAL_MIN_MILLIS = 800L
        const val MAX_PARTIAL_WINDOW_MILLIS = 5_000L
        const val CONTINUOUS_PARTIAL_WINDOW_MILLIS = 10_000L

        /** Matches the continuous partial window so no decoded audio is skipped. */
        const val CONTINUOUS_SEGMENT_MILLIS = 10_000L
        const val STOP_TIMEOUT_MILLIS = 4_000L
        const val SCO_TIMEOUT_MILLIS = 2_000L
        const val SCO_POLL_MILLIS = 25L
        const val MAX_DECODE_THREADS = 4
        const val CAPTURE_THREAD_NAME = "nawah-capture"
        const val DECODE_THREAD_NAME = "nawah-decode"
    }
}
