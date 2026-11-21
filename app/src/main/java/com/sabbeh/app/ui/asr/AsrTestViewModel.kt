package com.sabbeh.app.ui.asr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.core.model.AsrEngine
import com.sabbeh.data.asr.AsrEngineFactory
import com.sabbeh.domain.asr.AsrError
import com.sabbeh.domain.asr.AsrEvent
import com.sabbeh.domain.asr.AsrStartResult
import com.sabbeh.domain.asr.SpeechRecognizerEngine
import com.sabbeh.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class AsrTestUiState(
    val engine: AsrEngine = AsrEngine.VOSK,
    val isStarting: Boolean = false,
    val isListening: Boolean = false,
    val isStopping: Boolean = false,
    val partial: String = "",
    val finalText: String? = null,
    val amplitude: Float = 0f,
    val error: AsrError? = null,
    val silenceTimedOut: Boolean = false
)

/**
 * Drives the temporary M5 microphone test. M6 replaces this screen with the
 * recitation flow; the engine/event contract is already the one it will use.
 */
@HiltViewModel
class AsrTestViewModel
@Inject
constructor(
    private val engineFactory: AsrEngineFactory,
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    private val uiState = MutableStateFlow(AsrTestUiState())
    val state: StateFlow<AsrTestUiState> = uiState.asStateFlow()

    private var engine: SpeechRecognizerEngine? = null
    private var eventJob: Job? = null
    private var startJob: Job? = null
    private var stopJob: Job? = null

    fun start() {
        if (uiState.value.isStarting || uiState.value.isListening) return
        stopJob?.cancel()
        uiState.update {
            it.copy(
                isStarting = true,
                isStopping = false,
                error = null,
                partial = "",
                finalText = null,
                silenceTimedOut = false,
                amplitude = 0f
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
            uiState.update { it.copy(engine = settings.asrEngine) }

            eventJob?.cancel()
            eventJob = viewModelScope.launch { active.events.collect(::onEvent) }

            when (val result = active.start()) {
                AsrStartResult.Started -> Unit
                is AsrStartResult.Failed -> uiState.update {
                    it.copy(isStarting = false, error = result.error)
                }
            }
        }
    }

    fun stop() {
        val active = engine ?: return
        if (uiState.value.isStopping) return
        uiState.update { it.copy(isStopping = true) }
        stopJob?.cancel()
        stopJob = viewModelScope.launch {
            val stopped = withTimeoutOrNull(UI_STOP_TIMEOUT_MILLIS) {
                runCatching { active.stop() }
                true
            } ?: false
            if (!stopped) {
                // The engine did not wind down in time; abort the session so the
                // microphone is released and the button cannot stay stuck.
                withTimeoutOrNull(CANCEL_TIMEOUT_MILLIS) { runCatching { active.cancel() } }
            }
            uiState.update {
                it.copy(isStarting = false, isListening = false, isStopping = false, amplitude = 0f)
            }
        }
    }

    fun cancel() {
        val active = engine
        eventJob?.cancel()
        eventJob = null
        uiState.update {
            it.copy(
                isStarting = false,
                isListening = false,
                partial = "",
                amplitude = 0f
            )
        }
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
            // viewModelScope is already cancelled here; microphone teardown must
            // still run, so use a detached one-shot coroutine. Do not close the
            // shared engine: its model cache must stay reusable for recite mode.
            CoroutineScope(Dispatchers.Default).launch {
                runCatching { active.cancel() }
            }
        }
        super.onCleared()
    }

    private fun onEvent(event: AsrEvent) {
        uiState.update { state ->
            when (event) {
                is AsrEvent.Ready -> state.copy(
                    engine = event.engine,
                    isStarting = false,
                    isListening = true,
                    isStopping = false,
                    error = null
                )
                is AsrEvent.Partial -> state.copy(
                    partial = event.text,
                    isListening = true,
                    isStarting = false
                )
                is AsrEvent.Final -> state.copy(
                    finalText = event.text,
                    partial = "",
                    isListening = false,
                    isStarting = false,
                    isStopping = false
                )
                is AsrEvent.Amplitude -> state.copy(amplitude = event.level)
                AsrEvent.SilenceTimeout -> state.copy(
                    isListening = false,
                    isStarting = false,
                    isStopping = false,
                    amplitude = 0f,
                    silenceTimedOut = true
                )
                is AsrEvent.Error -> state.copy(
                    isListening = false,
                    isStarting = false,
                    isStopping = false,
                    amplitude = 0f,
                    error = event.error
                )
            }
        }
    }

    private companion object {
        const val UI_STOP_TIMEOUT_MILLIS = 6_000L
        const val CANCEL_TIMEOUT_MILLIS = 2_000L
    }
}
