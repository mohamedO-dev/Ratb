package com.sabbeh.data.asr

import com.sabbeh.core.model.AsrEngine
import com.sabbeh.data.asr.system.SystemSpeechRecognizerEngine
import com.sabbeh.data.asr.vosk.VoskSpeechRecognizerEngine
import com.sabbeh.data.asr.whisper.WhisperSpeechRecognizerEngine
import com.sabbeh.domain.asr.SpeechRecognizerEngine
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AsrEngineFactory
@Inject
constructor(
    private val vosk: VoskSpeechRecognizerEngine,
    private val whisper: WhisperSpeechRecognizerEngine,
    private val system: SystemSpeechRecognizerEngine
) {
    fun create(engine: AsrEngine): SpeechRecognizerEngine = when (engine) {
        AsrEngine.VOSK -> vosk
        AsrEngine.WHISPER -> whisper
        AsrEngine.SYSTEM -> system
    }
}
