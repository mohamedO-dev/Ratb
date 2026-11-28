package com.sabbeh.data.asr

import com.sabbeh.core.model.AsrEngine
import com.sabbeh.data.asr.nawah.NawahSpeechRecognizerEngine
import com.sabbeh.data.asr.system.SystemSpeechRecognizerEngine
import com.sabbeh.data.asr.vosk.VoskSpeechRecognizerEngine
import com.sabbeh.domain.asr.SpeechRecognizerEngine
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
