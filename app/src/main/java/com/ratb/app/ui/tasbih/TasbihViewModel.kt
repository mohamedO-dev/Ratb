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

    /**
     * The visible phrase that follows [index] in the picker, wrapping to the
     * first one. Null when the picker has a single phrase, so completing the
     * target leaves the selection where it is.
     */
    fun nextPhraseAfter(index: Int): Int? {
        val order = visibleOrder
        val position = order.indexOf(index)
        return if (order.size <= 1 || position < 0) {
            null
        } else {
            order[(position + 1) % order.size]
        }
    }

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
     * Repetitions already counted per phrase for the current utterance. Partial
     * decodes revisit the same repetitions while the transcript grows, so this
     * cursor lets each newly completed repetition count exactly once even when
     * the speaker switches dhikr during the utterance.
     */
    private val voiceCounted = mutableMapOf<Int, Int>()

    /**
     * Phrases that already reached their target in this utterance. Extra
     * repetitions decoded after the completion are ignored instead of wrapping
     * the counter or advancing the picker a second time.
     */
    private val voiceCompleted = mutableSetOf<Int>()

    /**
     * Canonical phrase counted at the end of the last final that a longer dhikr
     * can still absorb ("سبحان الله" → "سبحان الله وبحمده"). If the next
     * utterance continues that longer phrase, its short count is rolled back so
     * the repetition is counted once, as the longer dhikr.
     */
    private var pendingPrefix: Int? = null

    /**
     * True when the running engine keeps one session (and one loaded model)
     * across utterances, so a finished utterance must not restart the engine.
     */
    private var continuousSession = false

    /**
     * One session for the whole counting run: silence flushes the utterance but
     * the recognizer and model stay loaded, so the model is loaded once for all
     * dhikr instead of after every few repetitions.
     *
     * The endpoint is shorter than [AsrSessionConfig.Default] because tasbih
     * recitation pauses only after the final repetition: a trailing prefix dhikr
     * ("سبحان الله") is confirmed when silence flushes the utterance, so the
     * default 1.5 s tail would delay the last count. Recite mode keeps the
     * longer default for its full-verse pauses.
     */
    private val sessionConfig = AsrSessionConfig.Default.copy(
        continuous = true,
        silenceTimeoutMillis = TASBIH_SILENCE_TIMEOUT_MILLIS
    )

    /** Counts one tap and returns true when this tap completed the current target. */
    fun tap(): Boolean = increment(_uiState.value.phraseIndex, advanceOnTarget = true)

    /**
     * Counts one repetition of [phraseIndex] and reports a completed target.
     * With [advanceOnTarget], crossing the target also selects the next visible
     * dhikr, so a voice run keeps moving through the adhkar without a tap. A
     * phrase that is already at its target keeps the old wrap-to-one behaviour.
     */
    private fun increment(phraseIndex: Int, advanceOnTarget: Boolean = false): Boolean {
        val current = _uiState.value
        val target = current.target
        val count = current.counts[phraseIndex] ?: 0
        val next = if (target != null && count >= target) 1 else count + 1
        val completed = target != null && next >= target
        val crossed = target != null && count < target && next >= target
        val nextPhrase = if (crossed && advanceOnTarget) {
            current.nextPhraseAfter(phraseIndex)
        } else {
            null
        }
        _uiState.value = current.copy(
            counts = current.counts + (phraseIndex to next),
            phraseIndex = nextPhrase ?: current.phraseIndex,
            voice = current.voice.copy(outcome = null)
        )
        save()
        return completed
    }

    /** Resets the selected phrase only; the other counters keep their values. */
    fun reset() {
        val current = _uiState.value
        pendingPrefix = null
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
        val existing = allPhrases.indexOfFirst { TasbihPhraseSimilarity.isIdentical(it, phrase) }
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
        pendingPrefix = null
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
        pendingPrefix = null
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
        // ("سبحان الله" on the way to "سبحان الله وبحمده"), so a repetition that
        // still ends the transcript is left out until a later word confirms it.
        // Every phrase in the partial is applied, so starting a new dhikr is
        // counted and selected without waiting for the silence endpoint.
        val matches = matchVoiceAll(text, holdIncompletePrefix = true)
        if (matches.isNotEmpty()) countVoiceMatches(matches)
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
            pendingPrefix = null
            resetVoiceCount()
            if (!continuousSession) scheduleRestart()
            return
        }
        // A pause can split "سبحان الله وبحمده" into two finals. Stitch the
        // continuation back before matching, and roll back the short count.
        val matches = continuationMatches(text) ?: matchVoiceAll(text)
        val trailing = matches.firstOrNull { it.endsTranscript && it.canExtend }
        val trailingBefore = trailing?.let { _uiState.value.counts[it.phraseIndex] ?: 0 }
        if (matches.isNotEmpty()) {
            // The final decode can contain repetitions that the last partial
            // window did not reach yet. Count only the unseen remainder.
            countVoiceMatches(matches)
        } else {
            matchVoice(text)?.let { match ->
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
        pendingPrefix = trailing
            ?.takeIf { (_uiState.value.counts[it.phraseIndex] ?: 0) > (trailingBefore ?: 0) }
            ?.phraseIndex
        resetVoiceCount()
        if (!continuousSession) scheduleRestart()
    }

    /**
     * If the previous final ended on a dhikr that can grow, and this utterance
     * continues that longer dhikr, restores the opening words and returns the
     * matches for the whole phrase. The short repetition counted by the previous
     * final is removed, so it is not counted twice.
     */
    private fun continuationMatches(text: String): List<TasbihPhraseMatch>? {
        val previous = pendingPrefix
        pendingPrefix = null
        return previous?.let { phrase ->
            val matcherIndex = visibleOrder.indexOf(phrase)
            val extenderIndex = if (matcherIndex < 0) {
                null
            } else {
                voiceMatcher.continuationOf(matcherIndex, text)
            }
            extenderIndex?.let { index ->
                val extender = visibleOrder.getOrNull(index)
                if (extender == null) {
                    null
                } else {
                    val combined = allPhrases[phrase] + " " + voiceMatcher.joinConjunctions(text)
                    matchVoiceAll(combined)
                        .takeIf { matches -> matches.any { it.phraseIndex == extender } }
                        ?.also { decrement(phrase) }
                }
            }
        }
    }

    /** Removes one repetition that turned out to be the opening of a longer dhikr. */
    private fun decrement(phraseIndex: Int) {
        val current = _uiState.value
        val count = current.counts[phraseIndex] ?: return
        if (count <= 0) return
        _uiState.value = current.copy(counts = current.counts + (phraseIndex to count - 1))
        save()
    }

    /**
     * Counts the repetitions found in [matches] that the cursor has not counted
     * yet and follows the most recently spoken dhikr. Sliding partial decodes
     * revisit the same repetitions, so only the growth of each phrase's count is
     * applied; switching dhikr therefore never recounts the previous phrase.
     *
     * Once the primary (newest) phrase reaches its target, the picker advances
     * to the next visible dhikr and the remaining repetitions in the same decode
     * are dropped, so a long decode cannot wrap the counter or skip a dhikr.
     */
    private fun countVoiceMatches(matches: List<TasbihPhraseMatch>) {
        val pending = matches.mapNotNull { match ->
            val newCount = match.count - (voiceCounted[match.phraseIndex] ?: 0)
            if (newCount <= 0) null else match to newCount
        }
        val primary = pending.firstOrNull()?.first
        var primaryNewCount = 0
        var reachedTarget = false
        var advanced = false
        pending.forEach { (match, newCount) ->
            val allowAdvance = match.phraseIndex == primary?.phraseIndex
            val applied = applyMatch(match, newCount, allowAdvance) ?: return@forEach
            reachedTarget = reachedTarget || applied.completed
            if (allowAdvance) {
                primaryNewCount = applied.count
                advanced = applied.advanced
            }
        }
        val newest = primary ?: matches.first()
        if (shouldFollowVoice(primary, advanced) &&
            _uiState.value.phraseIndex != newest.phraseIndex
        ) {
            selectPhrase(newest.phraseIndex)
        }
        updateVoice {
            it.copy(
                outcome = TasbihVoiceOutcome(
                    phraseIndex = newest.phraseIndex,
                    score = newest.score,
                    completed = reachedTarget,
                    count = primaryNewCount
                )
            )
        }
    }

    /**
     * Applies one decoded phrase. Returns null when its repetitions are ignored:
     * already completed in this utterance, or already at the target from a tap.
     */
    private fun applyMatch(
        match: TasbihPhraseMatch,
        newCount: Int,
        allowAdvance: Boolean
    ): RepetitionBatch? {
        val index = match.phraseIndex
        // Consume the whole decoded count even when the repetition is dropped,
        // so the same extras are not revisited by the next partial.
        voiceCounted[index] = match.count
        val ignored = when {
            index in voiceCompleted -> true
            isAtTarget(index) -> {
                voiceCompleted += index
                true
            }
            else -> false
        }
        return if (ignored) null else applyRepetitions(index, newCount, allowAdvance)
    }

    /** Counts up to [newCount] repetitions, stopping at the target. */
    private fun applyRepetitions(
        phraseIndex: Int,
        newCount: Int,
        allowAdvance: Boolean
    ): RepetitionBatch {
        var applied = 0
        while (applied < newCount) {
            val before = _uiState.value.phraseIndex
            val completed = increment(phraseIndex, advanceOnTarget = allowAdvance)
            applied += 1
            if (completed) {
                voiceCompleted += phraseIndex
                mutableEffects.tryEmit(TasbihVoiceEffect.COMPLETED)
                val advanced = _uiState.value.phraseIndex != before
                return RepetitionBatch(applied, completed = true, advanced = advanced)
            }
            mutableEffects.tryEmit(TasbihVoiceEffect.COUNTED)
        }
        return RepetitionBatch(applied, completed = false, advanced = false)
    }

    private fun isAtTarget(phraseIndex: Int): Boolean {
        val target = _uiState.value.target ?: return false
        return (_uiState.value.counts[phraseIndex] ?: 0) >= target
    }

    private fun shouldFollowVoice(primary: TasbihPhraseMatch?, advanced: Boolean): Boolean =
        primary != null && !advanced && primary.phraseIndex !in voiceCompleted

    private data class RepetitionBatch(
        val count: Int,
        val completed: Boolean,
        val advanced: Boolean
    )

    private fun resetVoiceCount() {
        voiceCounted.clear()
        voiceCompleted.clear()
    }

    /** Maps the matcher's positions back to canonical phrase indices, newest first. */
    private fun matchVoiceAll(
        text: String,
        holdIncompletePrefix: Boolean = false
    ): List<TasbihPhraseMatch> = voiceMatcher
        .matchAll(text, holdIncompletePrefix)
        .mapNotNull { match ->
            visibleOrder.getOrNull(match.phraseIndex)?.let { canonical ->
                match.copy(phraseIndex = canonical)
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
        pendingPrefix = null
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

        /**
         * Silence that ends one counted utterance. Short enough to confirm the
         * last repetition quickly, long enough that a normal pause between the
         * words of one dhikr does not split it into two unmatched halves.
         */
        const val TASBIH_SILENCE_TIMEOUT_MILLIS = 1_000L
    }
}
