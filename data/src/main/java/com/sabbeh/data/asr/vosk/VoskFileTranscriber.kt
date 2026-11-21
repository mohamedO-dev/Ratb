package com.sabbeh.data.asr.vosk

import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.vosk.Recognizer

/**
 * Offline transcription of a 16 kHz mono PCM16 WAV through the same Vosk model
 * the microphone engine uses. This is the on-device half of the ASR evaluation
 * and the M5 exit check; it does not touch the microphone.
 */
class VoskFileTranscriber
@Inject
constructor(private val modelCache: VoskModelCache) {
    /** Loads the model once so callers can time the load separately from decode. */
    suspend fun preload(modelDirectory: String) {
        modelCache.acquire(modelDirectory)
        modelCache.release(modelDirectory)
    }

    suspend fun transcribe(modelDirectory: String, wavFile: File): String =
        withContext(Dispatchers.Default) {
            val audio = WavPcm16Reader.read(wavFile)
            require(audio.sampleRateHz == SAMPLE_RATE_HZ) {
                "Expected $SAMPLE_RATE_HZ Hz audio"
            }
            require(audio.channels == 1) { "Expected mono audio" }

            val model = modelCache.acquire(modelDirectory)
            try {
                Recognizer(model, SAMPLE_RATE_HZ.toFloat()).use { recognizer ->
                    val segments = mutableListOf<String>()
                    var index = 0
                    while (index < audio.samples.size) {
                        val count = minOf(FRAME_SAMPLES, audio.samples.size - index)
                        if (recognizer.acceptWaveForm(audio.samples, count)) {
                            VoskResultParser.final(recognizer.finalResult)
                                ?.text
                                ?.takeIf(String::isNotBlank)
                                ?.let(segments::add)
                        }
                        index += count
                    }
                    VoskResultParser.final(recognizer.finalResult)
                        ?.text
                        ?.takeIf(String::isNotBlank)
                        ?.let(segments::add)
                    segments.joinToString(" ").trim()
                }
            } finally {
                modelCache.release(modelDirectory)
            }
        }

    private companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val FRAME_SAMPLES = 1_600
    }
}
