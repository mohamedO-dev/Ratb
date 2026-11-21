package com.sabbeh.app.ui.recite

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.app.ui.toSchedulerSettings
import com.sabbeh.core.arabic.ArabicTextMatcher
import com.sabbeh.core.arabic.FeedbackWord
import com.sabbeh.core.arabic.MatchResult
import com.sabbeh.core.arabic.MatcherConfig
import com.sabbeh.core.arabic.RecitationFeedback
import com.sabbeh.core.model.AppSettings
import com.sabbeh.core.model.HideLevel
import com.sabbeh.core.model.LearningState
import com.sabbeh.core.model.ReviewLog
import com.sabbeh.core.model.ReviewMode
import com.sabbeh.core.model.Zekr
import com.sabbeh.core.scheduler.ReviewScheduler
import com.sabbeh.core.scheduler.StudyDay
import com.sabbeh.data.asr.AsrEngineFactory
import com.sabbeh.domain.asr.AsrError
import com.sabbeh.domain.asr.AsrEvent
import com.sabbeh.domain.asr.AsrSessionConfig
import com.sabbeh.domain.asr.AsrStartResult
import com.sabbeh.domain.asr.SpeechRecognizerEngine
import com.sabbeh.domain.common.Clock
import com.sabbeh.domain.common.IdGenerator
import com.sabbeh.domain.repository.ProgressRepository
import com.sabbeh.domain.repository.ReviewRepository
import com.sabbeh.domain.repository.SettingsRepository
import com.sabbeh.domain.repository.ZekrRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Duration
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class ReciteUiState(
    val isLoading: Boolean = true,
    val zekr: Zekr? = null,
    val settings: AppSettings = AppSettings.Default,
    val isStarting: Boolean = false,
    val isListening: Boolean = false,
    val isStopping: Boolean = false,
    val partial: String = "",
    val transcript: String? = null,
    val match: MatchResult? = null,
    val displayWords: List<String> = emptyList(),
    val expectedWords: List<FeedbackWord> = emptyList(),
    val transcriptWords: List<FeedbackWord> = emptyList(),
    val amplitude: Float = 0f,
    val error: AsrError? = null,
    val silenceTimedOut: Boolean = false,
    val isRevealed: Boolean = false,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val saveFailed: Boolean = false,
    val recordingPath: String? = null,
    val durationMs: Long = 0
) {
    val hasResult: Boolean
        get() = match != null

    val canConceal: Boolean
        get() = settings.defaultHideLevel != HideLevel.SHOW_ALL

    val isBusy: Boolean
        get() = isStarting || isListening || isStopping
}

private data class SessionState(
    val isStarting: Boolean = false,
    val isListening: Boolean = false,
    val isStopping: Boolean = false,
    val partial: String = "",
    val transcript: String? = null,
    val match: MatchResult? = null,
    val amplitude: Float = 0f,
    val error: AsrError? = null,
    val silenceTimedOut: Boolean = false,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val saveFailed: Boolean = false,
    val recordingPath: String? = null,
    val durationMs: Long = 0
)

/**
 * Drives one recitation attempt: microphone capture, transcript matching,
 * per-word feedback, and optional attempt/recording retention.
 *
 * Transcripts are matched in memory and are never logged. The review log stores
 * only the score/grade; the transcript column stays null in M6.
 */
@Suppress("LongParameterList", "TooManyFunctions")
@HiltViewModel
class ReciteViewModel
@Inject
constructor(
    savedStateHandle: SavedStateHandle,
    @param:ApplicationContext private val context: Context,
    private val engineFactory: AsrEngineFactory,
    private val settingsRepository: SettingsRepository,
    private val zekrRepository: ZekrRepository,
    private val reviewRepository: ReviewRepository,
    private val progressRepository: ProgressRepository,
    private val clock: Clock,
    private val idGenerator: IdGenerator
) : ViewModel() {
    private val zekrId: String = savedStateHandle.get<String>("zekrId").orEmpty()

    private val matcherConfig = MatcherConfig.Default
    private val matcher = ArabicTextMatcher(matcherConfig)
    private val sessionState = MutableStateFlow(SessionState())
    private val isRevealed = MutableStateFlow(false)

    private var engine: SpeechRecognizerEngine? = null
    private var eventJob: Job? = null
    private var startJob: Job? = null
    private var stopJob: Job? = null
    private var sessionStartedAt: java.time.Instant? = null
    private var currentRecordingPath: String? = null
    private var attemptSequence = 0

    private val zekrFlow = if (zekrId.isBlank()) {
        flowOf(null)
    } else {
        zekrRepository.observeZekr(zekrId)
    }

    val uiState: StateFlow<ReciteUiState> = combine(
        zekrFlow,
        settingsRepository.settings,
        sessionState,
        isRevealed
    ) { zekr, settings, session, revealed ->
        ReciteUiState(
            isLoading = false,
            zekr = zekr,
            settings = settings,
            isStarting = session.isStarting,
            isListening = session.isListening,
            isStopping = session.isStopping,
            partial = session.partial,
            transcript = session.transcript,
            match = session.match,
            displayWords = zekr?.let { RecitationFeedback.displayWords(it.arabicText) }.orEmpty(),
            expectedWords = session.match?.let(RecitationFeedback::expectedWords).orEmpty(),
            transcriptWords = session.match?.let(RecitationFeedback::transcriptWords).orEmpty(),
            amplitude = session.amplitude,
            error = session.error,
            silenceTimedOut = session.silenceTimedOut,
            isRevealed = revealed,
            isSaving = session.isSaving,
            saved = session.saved,
            saveFailed = session.saveFailed,
            recordingPath = session.recordingPath,
            durationMs = session.durationMs
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReciteUiState()
    )

    fun start() {
        if (uiState.value.isBusy) return
        stopJob?.cancel()
        clearPreviousRecording()
        isRevealed.value = false
        sessionState.value = SessionState(isStarting = true)
        startJob?.cancel()
        startJob = viewModelScope.launch {
            val settings = settingsRepository.settings.first()
            val active = engineFactory.create(settings.asrEngine)
            val previous = engine
            if (previous != null && previous !== active) {
                eventJob?.cancel()
                runCatching { previous.cancel() }
            }
            engine = active

            eventJob?.cancel()
            eventJob = viewModelScope.launch { active.events.collect(::onEvent) }

            val recordingPath = if (settings.saveRecordings) createRecordingPath() else null
            currentRecordingPath = recordingPath
            sessionStartedAt = clock.now()

            when (val result = active.start(AsrSessionConfig(recordingPath = recordingPath))) {
                AsrStartResult.Started -> Unit
                is AsrStartResult.Failed -> {
                    deleteRecordingFile(recordingPath)
                    currentRecordingPath = null
                    sessionState.update {
                        it.copy(isStarting = false, error = result.error)
                    }
                }
            }
        }
    }

    fun stop() {
        val active = engine ?: return
        if (sessionState.value.isStopping) return
        sessionState.update { it.copy(isStopping = true) }
        stopJob?.cancel()
        stopJob = viewModelScope.launch {
            val stopped = withTimeoutOrNull(UI_STOP_TIMEOUT_MILLIS) {
                runCatching { active.stop() }
                true
            } ?: false
            if (!stopped) {
                // Release the microphone even if the engine's final decode hangs.
                withTimeoutOrNull(CANCEL_TIMEOUT_MILLIS) { runCatching { active.cancel() } }
            }
            sessionState.update {
                it.copy(isStarting = false, isListening = false, isStopping = false, amplitude = 0f)
            }
        }
    }

    fun retry() {
        start()
    }

    fun toggleReveal() {
        isRevealed.update { !it }
    }

    fun deleteRecording() {
        val path = uiState.value.recordingPath ?: return
        runCatching { File(path).delete() }
        sessionState.update { it.copy(recordingPath = null) }
    }

    /**
     * Cancels an in-flight attempt. A completed result stays on screen; only the
     * transient capture state is cleared.
     */
    fun cancel() {
        val active = engine
        eventJob?.cancel()
        eventJob = null
        sessionState.update {
            it.copy(
                isStarting = false,
                isListening = false,
                partial = "",
                amplitude = 0f
            )
        }
        currentRecordingPath = null
        if (active != null) {
            viewModelScope.launch { runCatching { active.cancel() } }
        }
    }

    override fun onCleared() {
        eventJob?.cancel()
        startJob?.cancel()
        stopJob?.cancel()
        val active = engine
        if (active != null) {
            // viewModelScope is cancelled here; microphone teardown must still run.
            CoroutineScope(Dispatchers.Default).launch {
                runCatching { active.cancel() }
            }
        }
        super.onCleared()
    }

    private fun onEvent(event: AsrEvent) {
        when (event) {
            is AsrEvent.Ready -> sessionState.update {
                it.copy(isStarting = false, isListening = true, isStopping = false, error = null)
            }
            is AsrEvent.Partial -> sessionState.update {
                it.copy(partial = event.text, isStarting = false, isListening = true)
            }
            is AsrEvent.Final -> handleFinal(event.text)
            is AsrEvent.Amplitude -> sessionState.update { it.copy(amplitude = event.level) }
            AsrEvent.SilenceTimeout -> sessionState.update {
                it.copy(
                    isStarting = false,
                    isListening = false,
                    isStopping = false,
                    amplitude = 0f,
                    silenceTimedOut = true
                )
            }
            is AsrEvent.Error -> sessionState.update {
                it.copy(
                    isStarting = false,
                    isListening = false,
                    isStopping = false,
                    amplitude = 0f,
                    error = event.error
                )
            }
        }
    }

    private fun handleFinal(text: String) {
        val zekr = uiState.value.zekr ?: return
        val match = matcher.match(zekr.arabicText, text)
        val durationMs = sessionStartedAt
            ?.let { started -> Duration.between(started, clock.now()).toMillis() }
            ?: 0L
        val recordingPath = currentRecordingPath?.takeIf { path -> File(path).isFile }
        sessionState.update {
            it.copy(
                isStarting = false,
                isListening = false,
                isStopping = false,
                partial = "",
                transcript = text,
                match = match,
                amplitude = 0f,
                durationMs = durationMs,
                recordingPath = recordingPath,
                isSaving = true,
                saved = false,
                saveFailed = false
            )
        }
        saveAttempt(match, durationMs)
    }

    private fun saveAttempt(match: MatchResult, durationMs: Long) {
        viewModelScope.launch {
            val settings = settingsRepository.settings.first()
            val now = clock.now()
            val zone = java.time.ZoneId.systemDefault()
            val existing = runCatching { progressRepository.getProgress(zekrId) }.getOrNull()
            val updated = ReviewScheduler(settings.toSchedulerSettings(), zone)
                .grade(existing, match.grade, now, match.score)
                .copy(zekrId = zekrId)
            val log = ReviewLog(
                id = idGenerator.newId(),
                zekrId = zekrId,
                reviewedAt = now,
                mode = ReviewMode.RECITE,
                score = match.score,
                grade = match.grade,
                transcript = null,
                durationMs = durationMs,
                stateBefore = existing?.state ?: LearningState.NEW,
                stateAfter = updated.state,
                intervalAfter = updated.intervalDays,
                easeAfter = updated.easeFactor,
                lapsesAfter = updated.lapses
            )
            val result = runCatching {
                reviewRepository.recordReview(
                    log,
                    updated,
                    StudyDay.of(now, settings.dayStartHour, zone)
                )
            }
            sessionState.update {
                it.copy(
                    isSaving = false,
                    saved = result.isSuccess,
                    saveFailed = result.isFailure
                )
            }
        }
    }

    private fun createRecordingPath(): String? {
        val directory = File(context.filesDir, RECORDINGS_DIR)
        if (!directory.isDirectory && !directory.mkdirs()) return null
        val file = File(
            directory,
            "recite-$zekrId-${clock.now().toEpochMilli()}-${++attemptSequence}.wav"
        )
        return file.absolutePath
    }

    private fun clearPreviousRecording() {
        deleteRecordingFile(currentRecordingPath)
        currentRecordingPath = null
        sessionState.update { it.copy(recordingPath = null) }
    }

    private fun deleteRecordingFile(path: String?) {
        if (path != null) runCatching { File(path).delete() }
    }

    private companion object {
        const val RECORDINGS_DIR = "recordings"
        const val UI_STOP_TIMEOUT_MILLIS = 6_000L
        const val CANCEL_TIMEOUT_MILLIS = 2_000L
    }
}
