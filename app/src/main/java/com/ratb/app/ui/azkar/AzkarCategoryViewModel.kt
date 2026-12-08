@file:Suppress("TooManyFunctions")

package com.ratb.app.ui.azkar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ratb.core.model.Zekr
import com.ratb.data.asr.AsrEngineFactory
import com.ratb.domain.asr.AsrError
import com.ratb.domain.asr.AsrEvent
import com.ratb.domain.asr.AsrSessionConfig
import com.ratb.domain.asr.AsrStartResult
import com.ratb.domain.asr.SpeechRecognizerEngine
import com.ratb.domain.repository.BookRepository
import com.ratb.domain.repository.SettingsRepository
import com.ratb.domain.repository.ZekrRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class AzkarVoiceUiState(
    val enabled: Boolean = false,
    val isStarting: Boolean = false,
    val isListening: Boolean = false,
    val isStopping: Boolean = false,
    val partial: String = "",
    val amplitude: Float = 0f,
    val target: VoiceTarget? = null,
    val outcome: VoiceSubmission? = null,
    val error: AsrError? = null
)

data class AzkarCategoryUiState(
    val isLoading: Boolean = true,
    val title: String? = null,
    val zekrs: List<Zekr> = emptyList(),
    val bookTitles: Map<String, String> = emptyMap(),
    val counts: Map<String, Int> = emptyMap(),
    val voice: AzkarVoiceUiState = AzkarVoiceUiState()
)

/** One-shot haptics for a recognized repetition or a completed zekr. */
enum class AzkarVoiceEffect { PASSED, COMPLETED }

/**
 * Category detail with manual counters and an optional continuous voice
 * session. Voice mode follows whichever zekr is being recited, so the user can
 * start anywhere in the category and recite it hands-free.
 */
@HiltViewModel
class AzkarCategoryViewModel
@Inject
constructor(
    private val savedStateHandle: SavedStateHandle,
    zekrRepository: ZekrRepository,
    bookRepository: BookRepository,
    private val engineFactory: AsrEngineFactory,
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    private val key: String = savedStateHandle.get<String>(CATEGORY_ARG).orEmpty()
    private val selectedKey = MutableStateFlow(key)

    private val counts = MutableStateFlow(
        savedStateHandle.get<Map<String, Int>>(COUNTS_KEY).orEmpty()
    )
    private val voice = MutableStateFlow(AzkarVoiceUiState())

    private val mutableEffects = MutableSharedFlow<AzkarVoiceEffect>(
        extraBufferCapacity = EFFECT_BUFFER
    )
    val effects: SharedFlow<AzkarVoiceEffect> = mutableEffects.asSharedFlow()

    private var tracker: AzkarVoiceTracker? = null
    private var engine: SpeechRecognizerEngine? = null
    private var eventJob: Job? = null
    private var startJob: Job? = null
    private var restartJob: Job? = null

    @Volatile
    private var voiceEnabled: Boolean = false

    /**
     * True once the current utterance has counted a repetition from a partial
     * decode. The final decode belongs to the same speech, so counting it again
     * would double the repetition.
     */
    private var voiceCountedInUtterance: Boolean = false

    val uiState: StateFlow<AzkarCategoryUiState> = combine(
        zekrRepository.observeAllZekrs(),
        bookRepository.observeBookSummaries(),
        counts,
        voice,
        selectedKey
    ) { zekrs, books, countMap, voiceState, categoryKey ->
        val section = AzkarSections.group(zekrs).firstOrNull { it.key == categoryKey }
        val sectionZekrs = section?.zekrs.orEmpty()
        syncTracker(sectionZekrs)
        AzkarCategoryUiState(
            isLoading = false,
            title = section?.title,
            zekrs = sectionZekrs,
            bookTitles = books.associate { summary -> summary.book.id to summary.book.title },
            counts = countMap,
            voice = voiceState.copy(target = tracker?.target())
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AzkarCategoryUiState()
    )

    fun incrementCount(zekrId: String) {
        val active = tracker ?: return
        if (!active.increment(zekrId)) return
        voice.update { it.copy(outcome = null) }
        publishCounts()
    }

    fun resetCount(zekrId: String) {
        val active = tracker ?: return
        if (!active.reset(zekrId)) return
        voice.update { it.copy(outcome = null) }
        publishCounts()
    }

    /** Switches the visible category without losing counts of the previous one. */
    fun selectCategory(key: String) {
        if (key == selectedKey.value) return
        stopVoice()
        selectedKey.value = key
        savedStateHandle[CATEGORY_ARG] = key
    }

    fun toggleVoice() {
        if (voiceEnabled) stopVoice() else startVoice()
    }

    fun startVoice() {
        if (voiceEnabled) return
        voiceEnabled = true
        restartJob?.cancel()
        tracker?.clearHighlights()
        voice.update { it.copy(enabled = true, error = null, partial = "", amplitude = 0f) }
        startListening()
    }

    fun stopVoice() {
        val wasEnabled = voiceEnabled
        voiceEnabled = false
        voiceCountedInUtterance = false
        restartJob?.cancel()
        voice.update {
            it.copy(
                enabled = false,
                isStarting = false,
                isListening = false,
                isStopping = false,
                partial = "",
                amplitude = 0f,
                target = null
            )
        }
        if (!wasEnabled) return
        val active = engine ?: return
        viewModelScope.launch {
            withTimeoutOrNull(CANCEL_TIMEOUT_MILLIS) { runCatching { active.cancel() } }
        }
    }

    private fun startListening() {
        if (!voiceEnabled) return
        voiceCountedInUtterance = false
        voice.update {
            it.copy(
                isStarting = true,
                isListening = false,
                isStopping = false,
                partial = "",
                amplitude = 0f,
                error = null
            )
        }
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
            eventJob = viewModelScope.launch { active.events.collect(::onVoiceEvent) }

            if (!voiceEnabled) return@launch
            when (
                val result = active.start(
                    AsrSessionConfig.Default.copy(
                        silenceTimeoutMillis = AZKAR_SILENCE_TIMEOUT_MILLIS
                    )
                )
            ) {
                AsrStartResult.Started -> if (!voiceEnabled) {
                    runCatching { active.cancel() }
                }
                is AsrStartResult.Failed -> failVoice(result.error)
            }
        }
    }

    private fun onVoiceEvent(event: AsrEvent) {
        when (event) {
            is AsrEvent.Ready -> if (voiceEnabled) {
                voice.update {
                    it.copy(
                        isStarting = false,
                        isListening = true,
                        isStopping = false,
                        error = null
                    )
                }
            }
            is AsrEvent.Partial -> if (voiceEnabled) {
                handleVoicePartial(event.text)
                voice.update {
                    it.copy(partial = event.text, isStarting = false, isListening = true)
                }
            }
            is AsrEvent.Amplitude -> if (voiceEnabled) {
                voice.update { it.copy(amplitude = event.level) }
            }
            is AsrEvent.Final -> handleVoiceFinal(event.text)
            AsrEvent.SilenceTimeout -> if (voiceEnabled) {
                voiceCountedInUtterance = false
                voice.update {
                    it.copy(
                        isStarting = false,
                        isListening = false,
                        isStopping = false,
                        amplitude = 0f
                    )
                }
                scheduleRestart()
            }
            is AsrEvent.Error -> handleVoiceError(event.error)
        }
    }

    /**
     * Counts a repetition as soon as a partial decode completes the target, so
     * a card can finish before the engine's silence endpoint. Only one
     * repetition is counted per utterance; the final decode is skipped when a
     * partial already counted it.
     */
    private fun handleVoicePartial(text: String) {
        if (!voiceEnabled || voiceCountedInUtterance || text.isBlank()) return
        val submission = tracker?.submitPartial(text) ?: return
        voiceCountedInUtterance = true
        voice.update { it.copy(outcome = submission) }
        publishCounts()
        when {
            submission.completedZekr -> mutableEffects.tryEmit(AzkarVoiceEffect.COMPLETED)
            submission.passed -> mutableEffects.tryEmit(AzkarVoiceEffect.PASSED)
        }
    }

    private fun handleVoiceFinal(text: String) {
        if (!voiceEnabled) return
        voice.update {
            it.copy(
                isStarting = false,
                isListening = false,
                isStopping = false,
                partial = "",
                amplitude = 0f
            )
        }
        val countedLive = voiceCountedInUtterance
        voiceCountedInUtterance = false
        if (text.isBlank() || countedLive) {
            scheduleRestart()
            return
        }
        val submission = tracker?.submit(text)
        if (submission != null) {
            voice.update { it.copy(outcome = submission) }
            publishCounts()
            when {
                submission.completedZekr -> mutableEffects.tryEmit(AzkarVoiceEffect.COMPLETED)
                submission.passed -> mutableEffects.tryEmit(AzkarVoiceEffect.PASSED)
            }
        }
        scheduleRestart()
    }

    private fun handleVoiceError(error: AsrError) {
        if (!voiceEnabled) return
        if (error == AsrError.NO_SPEECH || error == AsrError.ENGINE_BUSY) {
            voiceCountedInUtterance = false
            voice.update {
                it.copy(
                    isStarting = false,
                    isListening = false,
                    isStopping = false,
                    partial = "",
                    amplitude = 0f
                )
            }
            scheduleRestart()
            return
        }
        failVoice(error)
    }

    private fun scheduleRestart() {
        if (!voiceEnabled) return
        restartJob?.cancel()
        restartJob = viewModelScope.launch {
            delay(RESTART_DELAY_MILLIS)
            startListening()
        }
    }

    private fun failVoice(error: AsrError) {
        voiceEnabled = false
        voice.update {
            it.copy(
                enabled = false,
                isStarting = false,
                isListening = false,
                isStopping = false,
                partial = "",
                amplitude = 0f,
                error = error
            )
        }
    }

    private fun syncTracker(zekrs: List<Zekr>) {
        val current = tracker
        if (current != null && current.zekrIds == zekrs.map(Zekr::id)) return
        tracker = if (zekrs.isEmpty()) null else AzkarVoiceTracker(zekrs, counts.value)
        tracker?.counts()?.let(::mergeCounts)
    }

    private fun publishCounts() {
        tracker?.counts()?.let(::mergeCounts)
    }

    /**
     * Counts are kept in one map for every category the screen has visited, so
     * switching tabs never resets progress from another tab.
     */
    private fun mergeCounts(value: Map<String, Int>) {
        counts.update { current -> current + value }
        savedStateHandle[COUNTS_KEY] = counts.value
    }

    override fun onCleared() {
        voiceEnabled = false
        eventJob?.cancel()
        startJob?.cancel()
        restartJob?.cancel()
        val active = engine
        if (active != null) {
            // viewModelScope is already cancelled; release the microphone from a
            // detached one-shot coroutine. The shared engine is not closed.
            CoroutineScope(Dispatchers.Default).launch {
                runCatching { active.cancel() }
            }
        }
        super.onCleared()
    }

    companion object {
        const val CATEGORY_ARG = "category"
        private const val COUNTS_KEY = "azkar_counts"
        private const val EFFECT_BUFFER = 8
        private const val RESTART_DELAY_MILLIS = 600L
        private const val CANCEL_TIMEOUT_MILLIS = 2_000L

        /**
         * Shorter than the 1.5 s engine default so a zekr is finalized and the
         * next card can start without a long pause after the last word.
         */
        private const val AZKAR_SILENCE_TIMEOUT_MILLIS = 1_200L
    }
}
