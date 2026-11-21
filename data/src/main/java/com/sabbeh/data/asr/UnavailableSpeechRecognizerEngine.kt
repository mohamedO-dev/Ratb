package com.sabbeh.data.asr

import com.sabbeh.core.model.AsrEngine
import com.sabbeh.domain.asr.AsrError
import com.sabbeh.domain.asr.AsrEvent
import com.sabbeh.domain.asr.AsrSessionConfig
import com.sabbeh.domain.asr.AsrStartResult
import com.sabbeh.domain.asr.SpeechRecognizerEngine
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Placeholder for an engine that is catalogued but not shipped. The current
 * settings enum still reserves [AsrEngine.WHISPER]; selecting it must fail
 * loudly rather than silently fall back to a different engine and say nothing.
 */
@Singleton
class UnavailableSpeechRecognizerEngine
@Inject
constructor() : SpeechRecognizerEngine {
    override val engine: AsrEngine = AsrEngine.WHISPER

    private val eventFlow = MutableSharedFlow<AsrEvent>(extraBufferCapacity = 4)
    override val events: Flow<AsrEvent> = eventFlow.asSharedFlow()

    override suspend fun start(config: AsrSessionConfig): AsrStartResult {
        eventFlow.emit(AsrEvent.Error(AsrError.UNAVAILABLE, "whisper-not-shipped"))
        return AsrStartResult.Failed(AsrError.UNAVAILABLE)
    }

    override suspend fun stop() = Unit

    override suspend fun cancel() = Unit

    override suspend fun close() = Unit
}
