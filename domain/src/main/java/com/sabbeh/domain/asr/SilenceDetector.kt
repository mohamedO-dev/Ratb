package com.sabbeh.domain.asr

/**
 * Deterministic energy-based endpointing.
 *
 * Feed fixed-duration, non-overlapping frames with their normalized level. The
 * detector ignores noise until speech crosses [speechThreshold], then ends the
 * utterance after [silenceTimeoutMillis] of quiet or
 * [maxUtteranceMillis] of speech. Frame duration is supplied by the caller, so
 * the detector has no clock, Android, or I/O dependency.
 */
class SilenceDetector(
    private val speechThreshold: Float = DEFAULT_SPEECH_THRESHOLD,
    private val silenceTimeoutMillis: Long = AsrSessionConfig.DEFAULT_SILENCE_TIMEOUT_MILLIS,
    private val maxUtteranceMillis: Long = AsrSessionConfig.DEFAULT_MAX_UTTERANCE_MILLIS
) {
    init {
        require(speechThreshold > 0f && speechThreshold < 1f) {
            "speechThreshold must be between 0 and 1"
        }
        require(silenceTimeoutMillis > 0) { "silenceTimeoutMillis must be positive" }
        require(maxUtteranceMillis > 0) { "maxUtteranceMillis must be positive" }
    }

    var hasSpeech: Boolean = false
        private set

    var elapsedMillis: Long = 0
        private set

    var trailingSilenceMillis: Long = 0
        private set

    var isFinished: Boolean = false
        private set

    @Suppress("ReturnCount") // Each exit is a distinct state transition.
    fun onFrame(level: Float, frameMillis: Long): Signal {
        require(frameMillis > 0) { "frameMillis must be positive" }
        if (isFinished) return Signal.NONE

        val isSpeech = level >= speechThreshold
        if (!hasSpeech) {
            if (!isSpeech) return Signal.NONE
            hasSpeech = true
            elapsedMillis = frameMillis
            trailingSilenceMillis = 0
            return finishIfTooLong() ?: Signal.SPEECH_STARTED
        }

        elapsedMillis += frameMillis
        trailingSilenceMillis = if (isSpeech) 0 else trailingSilenceMillis + frameMillis

        finishIfTooLong()?.let { return it }
        if (trailingSilenceMillis >= silenceTimeoutMillis) {
            isFinished = true
            return Signal.SPEECH_ENDED
        }
        return Signal.NONE
    }

    fun reset() {
        hasSpeech = false
        elapsedMillis = 0
        trailingSilenceMillis = 0
        isFinished = false
    }

    private fun finishIfTooLong(): Signal? {
        if (elapsedMillis < maxUtteranceMillis) return null
        isFinished = true
        return Signal.MAX_DURATION_REACHED
    }

    enum class Signal {
        NONE,
        SPEECH_STARTED,
        SPEECH_ENDED,
        MAX_DURATION_REACHED
    }

    companion object {
        /** About -39 dBFS: above room noise but below normal speech. */
        const val DEFAULT_SPEECH_THRESHOLD = 0.35f
    }
}
