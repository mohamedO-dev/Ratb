package com.ratb.data.asr

import com.ratb.core.model.AsrEngine
import com.ratb.data.asr.nawah.NawahSpeechRecognizerEngine
import com.ratb.data.asr.system.SystemSpeechRecognizerEngine
import com.ratb.data.asr.vosk.VoskSpeechRecognizerEngine
import com.ratb.domain.asr.SpeechRecognizerEngine
import javax.inject.Inject
import javax.inject.Singleton

/** Resolves the configured engine to the singleton that owns the microphone. */
@Singleton
class AsrEngineFactory
@Inject
constructor(
    private val vosk: VoskSpeechRecognizerEngine,
    private val system: SystemSpeechRecognizerEngine,
    private val nawah: NawahSpeechRecognizerEngine
) {
    fun create(engine: AsrEngine): SpeechRecognizerEngine = when (engine) {
        AsrEngine.VOSK -> vosk
        AsrEngine.NAWAH -> nawah
        AsrEngine.SYSTEM -> system
    }
}
