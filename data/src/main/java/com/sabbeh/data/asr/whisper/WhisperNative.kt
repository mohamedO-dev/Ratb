package com.sabbeh.data.asr.whisper

/**
 * JNI bridge to the vendored whisper.cpp build.
 *
 * The native library is loaded once per process. Methods must never log audio
 * or transcript text; the engine only maps non-zero handles and null results to
 * typed errors.
 */
internal object WhisperNative {
    init {
        System.loadLibrary("sabbeh_whisper")
    }

    external fun initContext(modelPath: String, threads: Int): Long

    external fun freeContext(pointer: Long)

    external fun transcribe(
        pointer: Long,
        pcm: ShortArray,
        language: String,
        beamSize: Int,
        threads: Int
    ): String?
}
