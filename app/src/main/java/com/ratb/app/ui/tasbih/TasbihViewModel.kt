@file:Suppress("TooManyFunctions")

package com.ratb.app.ui.tasbih

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ratb.app.R
import com.ratb.data.asr.AsrEngineFactory
import com.ratb.domain.asr.AsrError
import com.ratb.domain.asr.AsrEvent
import com.ratb.domain.asr.AsrSessionConfig
import com.ratb.domain.asr.AsrStartResult
import com.ratb.domain.asr.SpeechRecognizerEngine
import com.ratb.domain.repository.SettingsRepository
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
    val visiblePhrases: Set<Int> = emptySet(),
    val customPhrases: List<String> = emptyList(),
    val voice: TasbihVoiceUiState = TasbihVoiceUiState()
) {
    /** Repetitions for the selected phrase only; every phrase counts on its own. */
    val count: Int get() = counts[phraseIndex] ?: 0

    val isComplete: Boolean get() = target != null && count >= target

    /** Phrase indices shown in the picker, in the canonical order. */
    val visibleOrder: List<Int> get() = visiblePhrases.sorted()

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
    private val builtInPhrases = context.resources
        .getStringArray(R.array.tasbih_phrases_arabic)
        .toList()

    /** Dhikr added by the user, kept after the built-in ones in insertion order. */
    private var customPhrases: List<String> = loadCustomPhrases()

    /** Built-in and custom dhikr; indices stay stable as custom ones are appended. */
    private val allPhrases: List<String> get() = builtInPhrases + customPhrases

    /** Canonical indices currently in the picker, in the order they are shown. */
    private var visibleOrder: List<Int> = emptyList()

    /** Matcher over the visible dhikr only; its indices map through [visibleOrder]. */
    private var voiceMatcher: TasbihVoiceMatcher = TasbihVoiceMatcher(emptyList())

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

    /** Phrase [voiceCounted] belongs to; changing the dhikr restarts the cursor. */
    private var voiceCountedPhrase: Int? = null

    /**
     * True when the running engine keeps one session (and one loaded model)
     * across utterances, so a finished utterance must not restart the engine.
     */
    private var continuousSession = false

    /**
     * One session for the whole counting run: silence flushes the utterance but
     * the recognizer and model stay loaded, so the model is loaded once for all
     * dhikr instead of after every few repetitions.
     */
    private val sessionConfig = AsrSessionConfig.Default.copy(continuous = true)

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
        resetVoiceCount()
        save()
    }

    fun selectTarget(target: Int?) {
        _uiState.value = _uiState.value.copy(target = target)
        save()
    }

    fun selectPhrase(index: Int) {
        val current = _uiState.value
        if (current.phraseIndex != index) resetVoiceCount()
        _uiState.value = current.copy(
            phraseIndex = index,
            voice = current.voice.copy(outcome = null)
        )
        save()
    }

    /**
     * Appends a custom dhikr to the picker and selects it. Text that already
     * exists in the picker is selected instead of added a second time.
     */
    fun addCustomPhrase(text: String) {
        val phrase = text.trim()
        if (phrase.isEmpty()) return
        val existing = allPhrases.indexOfFirst { it.trim() == phrase }
        val index = if (existing >= 0) {
            existing
        } else {
            customPhrases = customPhrases + phrase
            allPhrases.lastIndex
        }
        val current = _uiState.value
        applyVisibility(
            current.copy(
                customPhrases = customPhrases,
                visiblePhrases = current.visiblePhrases + index,
                phraseIndex = index
            )
        )
    }

    /** Adds or removes a dhikr from the picker. The last visible dhikr stays. */
    fun togglePhraseVisible(index: Int) {
        val current = _uiState.value
        val visible = current.visiblePhrases
        if (index !in allPhrases.indices) return
        val updated = if (index in visible) visible - index else visible + index
        if (updated.isEmpty()) return
        val next = current.copy(
            visiblePhrases = updated,
            phraseIndex = current.phraseIndex.takeIf { it in updated } ?: updated.min(),
            counts = current.counts.filterKeys { it in updated }
        )
        applyVisibility(next)
    }

    private fun applyVisibility(state: TasbihUiState) {
        val phraseChanged = state.phraseIndex != _uiState.value.phraseIndex
        _uiState.value = state.copy(voice = state.voice.copy(outcome = null))
        rebuildMatcher(state.visibleOrder)
        if (phraseChanged) resetVoiceCount()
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
        resetVoiceCount()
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
        resetVoiceCount()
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
        resetVoiceCount()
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
            continuousSession = true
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
            when (val result = active.start(sessionConfig)) {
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
                resetVoiceCount()
                updateVoice {
                    it.copy(
                        isStarting = false,
                        isListening = false,
                        isStopping = false,
                        amplitude = 0f
                    )
                }
                // Continuous engines stay open, so only restart a session that
                // actually ended.
                if (!continuousSession) scheduleRestart()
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
        // A live partial can end on the opening words of a longer dhikr
        // ("سبحان الله" on the way to "سبحان الله وبحمده"), so the trailing
        // repetition is only counted once a final decode confirms the phrase.
        val match = matchVoice(text, holdIncompletePrefix = true) ?: return
        if (match.passed) countVoiceMatch(match)
    }

    /**
     * A flush can carry more repetitions than the live partial window saw (the
     * Nawah partial only covers the last few seconds), so the whole utterance
     * is matched here and every not-yet-counted repetition is counted.
     */
    private fun handleVoiceFinal(text: String) {
        if (!voiceEnabled) return
        updateVoice {
            it.copy(
                isStarting = false,
                isListening = continuousSession,
                isStopping = false,
                partial = "",
                amplitude = 0f
            )
        }
        if (text.isBlank()) {
            resetVoiceCount()
            if (!continuousSession) scheduleRestart()
            return
        }
        val match = matchVoice(text)
        if (match != null) {
            if (match.passed) {
                // The final decode can contain repetitions that the last partial
                // window did not reach yet. Count only the unseen remainder.
                countVoiceMatch(match)
                if (_uiState.value.phraseIndex != match.phraseIndex) {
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
        resetVoiceCount()
        if (!continuousSession) scheduleRestart()
    }

    /**
     * Counts the repetitions in [match] that the cursor has not counted yet.
     * Sliding partial decodes revisit the same repetitions, so only the growth
     * of the repetition count is applied. The cursor follows the dhikr that is
     * being recited: switching phrase starts counting that phrase from zero.
     */
    private fun countVoiceMatch(match: TasbihPhraseMatch) {
        if (voiceCountedPhrase != match.phraseIndex) {
            voiceCounted = 0
            voiceCountedPhrase = match.phraseIndex
        }
        val newCount = match.count - voiceCounted
        if (newCount <= 0) return
        applyVoiceMatch(match, newCount)
        voiceCounted = match.count
        voiceCountedPhrase = match.phraseIndex
    }

    private fun resetVoiceCount() {
        voiceCounted = 0
        voiceCountedPhrase = null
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

    /** Maps the matcher's position back to the canonical phrase index. */
    private fun matchVoice(
        text: String,
        holdIncompletePrefix: Boolean = false
    ): TasbihPhraseMatch? = voiceMatcher.match(text, holdIncompletePrefix)?.let { match ->
        visibleOrder.getOrNull(match.phraseIndex)?.let { canonical ->
            match.copy(phraseIndex = canonical)
        }
    }

    private fun rebuildMatcher(order: List<Int> = _uiState.value.visibleOrder) {
        visibleOrder = order
        voiceMatcher = TasbihVoiceMatcher(order.map { allPhrases[it] })
    }

    private fun handleVoiceError(error: AsrError) {
        if (!voiceEnabled) return
        if (error == AsrError.NO_SPEECH || error == AsrError.ENGINE_BUSY) {
            resetVoiceCount()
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
        resetVoiceCount()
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
        val storedVisible = prefs.getString(KEY_VISIBLE, null)
            ?.split(SEPARATOR)
            ?.mapNotNull(String::toIntOrNull)
            ?.filter { it in allPhrases.indices }
            ?.toSet()
            ?.takeIf(Set<Int>::isNotEmpty)
            ?: allPhrases.indices.toSet()
        val storedPhrase = prefs.getInt(KEY_PHRASE, 0)
        return TasbihUiState(
            target = storedTarget.takeIf { it != TasbihUiState.FREE_TARGET },
            phraseIndex = storedPhrase.takeIf { it in storedVisible } ?: storedVisible.min(),
            visiblePhrases = storedVisible,
            customPhrases = customPhrases
        ).also { rebuildMatcher(it.visibleOrder) }
    }

    private fun loadCustomPhrases(): List<String> {
        val count = prefs.getInt(KEY_CUSTOM_COUNT, 0)
        return (0 until count)
            .mapNotNull { index -> prefs.getString(customKey(index), null) }
            .filter { it.isNotBlank() }
    }

    private fun save() {
        val state = _uiState.value
        val previouslyStored = prefs.getInt(KEY_CUSTOM_COUNT, 0)
        val editor = prefs.edit()
            .putInt(KEY_TARGET, state.target ?: TasbihUiState.FREE_TARGET)
            .putInt(KEY_PHRASE, state.phraseIndex)
            .putString(KEY_VISIBLE, state.visibleOrder.joinToString(SEPARATOR))
            .putInt(KEY_CUSTOM_COUNT, state.customPhrases.size)
        state.customPhrases.forEachIndexed { index, phrase ->
            editor.putString(customKey(index), phrase)
        }
        for (index in state.customPhrases.size until previouslyStored) {
            editor.remove(customKey(index))
        }
        editor.apply()
    }

    private fun customKey(index: Int): String = KEY_CUSTOM_PREFIX + index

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
        const val KEY_VISIBLE = "visible_phrases"
        const val KEY_CUSTOM_COUNT = "custom_phrase_count"
        const val KEY_CUSTOM_PREFIX = "custom_phrase_"
        const val SEPARATOR = ","
        const val EFFECT_BUFFER = 8
        const val RESTART_DELAY_MILLIS = 600L
        const val CANCEL_TIMEOUT_MILLIS = 2_000L
    }
}
