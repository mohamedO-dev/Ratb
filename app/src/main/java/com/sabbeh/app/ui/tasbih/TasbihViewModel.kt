@file:Suppress("TooManyFunctions")

package com.sabbeh.app.ui.tasbih

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.app.R
import com.sabbeh.data.asr.AsrEngineFactory
import com.sabbeh.domain.asr.AsrError
import com.sabbeh.domain.asr.AsrEvent
import com.sabbeh.domain.asr.AsrStartResult
import com.sabbeh.domain.asr.SpeechRecognizerEngine
import com.sabbeh.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Result of the last finished utterance in tasbih voice mode. */
data class TasbihVoiceOutcome(
    val phraseIndex: Int?,
    val score: Int,
    val completed: Boolean,
    val count: Int = 0
)

data class TasbihVoiceUiState(
    val enabled: Boolean = false,
    val isStarting: Boolean = false,
    val isListening: Boolean = false,
    val isStopping: Boolean = false,
    val partial: String = "",
    val amplitude: Float = 0f,
    val outcome: TasbihVoiceOutcome? = null,
    val error: AsrError? = null
)

data class TasbihUiState(
    val counts: Map<Int, Int> = emptyMap(),
    val target: Int? = DEFAULT_TARGET,
    val phraseIndex: Int = 0,
    val voice: TasbihVoiceUiState = TasbihVoiceUiState()
) {
    /** Repetitions for the selected phrase only; every phrase counts on its own. */
    val count: Int get() = counts[phraseIndex] ?: 0

    val isComplete: Boolean get() = target != null && count >= target

    companion object {
        const val DEFAULT_TARGET = 33
        val TARGETS: List<Int?> = listOf(33, 99, 100, 1000, null)
        const val FREE_TARGET = -1
    }
}

/** One-shot haptics for a recognized repetition or a completed target. */
enum class TasbihVoiceEffect { COUNTED, COMPLETED }

@HiltViewModel
class TasbihViewModel
@Inject
constructor(
    @ApplicationContext context: Context,
    private val engineFactory: AsrEngineFactory,
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val voiceMatcher = TasbihVoiceMatcher(
        context.resources.getStringArray(R.array.tasbih_phrases_arabic).toList()
    )

    private val _uiState = MutableStateFlow(load())
    val uiState: StateFlow<TasbihUiState> = _uiState.asStateFlow()

    private val mutableEffects = MutableSharedFlow<TasbihVoiceEffect>(
        extraBufferCapacity = EFFECT_BUFFER
    )
    val effects: SharedFlow<TasbihVoiceEffect> = mutableEffects.asSharedFlow()

    private var engine: SpeechRecognizerEngine? = null
    private var eventJob: Job? = null
    private var startJob: Job? = null
    private var restartJob: Job? = null

    @Volatile
    private var voiceEnabled: Boolean = false

    /**
     * Repetitions already counted for the current utterance. Partial decodes can
     * expose the same phrase more than once while the transcript grows, so this
     * cursor lets each newly completed repetition count exactly once.
     */
    private var voiceCounted = 0

    /** Counts one tap and returns true when this tap completed the current target. */
    fun tap(): Boolean {
        val current = _uiState.value
        val target = current.target
        val next = if (target != null && current.count >= target) 1 else current.count + 1
        val completed = target != null && next >= target
        _uiState.value = current.copy(
            counts = current.counts + (current.phraseIndex to next),
            voice = current.voice.copy(outcome = null)
        )
        save()
        return completed
    }

    /** Resets the selected phrase only; the other counters keep their values. */
    fun reset() {
        val current = _uiState.value
        _uiState.value = current.copy(
            counts = current.counts - current.phraseIndex,
            voice = current.voice.copy(outcome = null)
        )
        save()
    }

    fun selectTarget(target: Int?) {
        _uiState.value = _uiState.value.copy(target = target)
        save()
    }

    fun selectPhrase(index: Int) {
        val current = _uiState.value
        _uiState.value = current.copy(
            phraseIndex = index,
            voice = current.voice.copy(outcome = null)
        )
        save()
    }

    /**
     * Starts continuous listening. Each final transcript is matched against the
     * known dhikr phrases; a passing phrase is selected and counted exactly like
     * a manual tap.
     */
    fun startVoice() {
        if (voiceEnabled) return
        voiceEnabled = true
        voiceCounted = 0
        restartJob?.cancel()
        updateVoice {
            it.copy(
                enabled = true,
                error = null,
                partial = "",
                amplitude = 0f,
                outcome = null
            )
        }
        startListening()
    }

    fun stopVoice() {
        val wasEnabled = voiceEnabled
        voiceEnabled = false
        voiceCounted = 0
        restartJob?.cancel()
        updateVoice {
            it.copy(
                enabled = false,
                isStarting = false,
                isListening = false,
                isStopping = false,
                partial = "",
                amplitude = 0f,
                outcome = null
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
        voiceCounted = 0
        updateVoice {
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
            when (val result = active.start()) {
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
                updateVoice {
                    it.copy(
                        isStarting = false,
                        isListening = true,
                        isStopping = false,
                        error = null
                    )
                }
            }
            is AsrEvent.Partial -> if (voiceEnabled) {
                updateVoice {
                    it.copy(partial = event.text, isStarting = false, isListening = true)
                }
                handleVoicePartial(event.text)
            }
            is AsrEvent.Amplitude -> if (voiceEnabled) {
                updateVoice { it.copy(amplitude = event.level) }
            }
            is AsrEvent.Final -> handleVoiceFinal(event.text)
            AsrEvent.SilenceTimeout -> if (voiceEnabled) {
                voiceCounted = 0
                updateVoice {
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
     * Counts repetitions as soon as a partial decode contains them. The engine
     * emits a new partial whenever the text changes, so "سبحان الله" repeated
     * three times increments the counter while the user is still speaking.
     */
    private fun handleVoicePartial(text: String) {
        if (!voiceEnabled || text.isBlank()) return
        val match = voiceMatcher.match(text)
        if (match != null && match.passed && match.count > voiceCounted) {
            val newCount = match.count - voiceCounted
            voiceCounted = match.count
            applyVoiceMatch(match, newCount)
        }
    }

    private fun handleVoiceFinal(text: String) {
        if (!voiceEnabled) return
        updateVoice {
            it.copy(
                isStarting = false,
                isListening = false,
                isStopping = false,
                partial = "",
                amplitude = 0f
            )
        }
        if (text.isBlank()) {
            voiceCounted = 0
            scheduleRestart()
            return
        }
        val match = voiceMatcher.match(text)
        if (match != null) {
            if (match.passed) {
                // The final decode can contain repetitions that the last partial
                // window did not reach yet. Count only the unseen remainder.
                val newCount = (match.count - voiceCounted).coerceAtLeast(0)
                if (newCount > 0) {
                    applyVoiceMatch(match, newCount)
                } else if (_uiState.value.phraseIndex != match.phraseIndex) {
                    selectPhrase(match.phraseIndex)
                }
            } else {
                updateVoice {
                    it.copy(
                        outcome = TasbihVoiceOutcome(
                            phraseIndex = null,
                            score = match.score,
                            completed = false,
                            count = 0
                        )
                    )
                }
            }
        }
        voiceCounted = 0
        scheduleRestart()
    }

    private fun applyVoiceMatch(match: TasbihPhraseMatch, newCount: Int) {
        if (_uiState.value.phraseIndex != match.phraseIndex) {
            selectPhrase(match.phraseIndex)
        }
        var reachedTarget = false
        repeat(newCount) {
            val completed = tap()
            reachedTarget = reachedTarget || completed
            mutableEffects.tryEmit(
                if (completed) TasbihVoiceEffect.COMPLETED else TasbihVoiceEffect.COUNTED
            )
        }
        updateVoice {
            it.copy(
                outcome = TasbihVoiceOutcome(
                    phraseIndex = match.phraseIndex,
                    score = match.score,
                    completed = reachedTarget,
                    count = newCount
                )
            )
        }
    }

    private fun handleVoiceError(error: AsrError) {
        if (!voiceEnabled) return
        if (error == AsrError.NO_SPEECH || error == AsrError.ENGINE_BUSY) {
            voiceCounted = 0
            updateVoice {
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
        voiceCounted = 0
        updateVoice {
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

    private fun updateVoice(transform: (TasbihVoiceUiState) -> TasbihVoiceUiState) {
        _uiState.update { state -> state.copy(voice = transform(state.voice)) }
    }

    /** Counters are intentionally not stored, so each session starts from zero. */
    private fun load(): TasbihUiState {
        val storedTarget = prefs.getInt(KEY_TARGET, TasbihUiState.DEFAULT_TARGET)
        return TasbihUiState(
            target = storedTarget.takeIf { it != TasbihUiState.FREE_TARGET },
            phraseIndex = prefs.getInt(KEY_PHRASE, 0).coerceAtLeast(0)
        )
    }

    private fun save() {
        val state = _uiState.value
        prefs.edit()
            .putInt(KEY_TARGET, state.target ?: TasbihUiState.FREE_TARGET)
            .putInt(KEY_PHRASE, state.phraseIndex)
            .apply()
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

    private companion object {
        const val PREFS_NAME = "tasbih_counter"
        const val KEY_TARGET = "target"
        const val KEY_PHRASE = "phrase"
        const val EFFECT_BUFFER = 8
        const val RESTART_DELAY_MILLIS = 600L
        const val CANCEL_TIMEOUT_MILLIS = 2_000L
    }
}
