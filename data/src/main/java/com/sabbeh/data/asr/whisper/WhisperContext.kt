package com.sabbeh.data.asr.whisper

/** Owns one native whisper.cpp context. */
internal class WhisperContext(private val pointer: Long) : AutoCloseable {
    fun transcribe(pcm: ShortArray, beamSize: Int, threads: Int): String? =
        WhisperNative.transcribe(pointer, pcm, LANGUAGE, beamSize, threads)

    override fun close() {
        WhisperNative.freeContext(pointer)
    }

    private companion object {
        const val LANGUAGE = "ar"
    }
}
