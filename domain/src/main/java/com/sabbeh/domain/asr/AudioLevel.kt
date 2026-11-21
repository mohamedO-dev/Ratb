package com.sabbeh.domain.asr

import kotlin.math.log10

/**
 * Level math shared by the capture loop, the silence gate, and the UI meter.
 *
 * PCM16 samples are converted to a `0f..1f` level over a -60 dBFS floor. The
 * mapping is logarithmic so a meter moves usefully at normal speaking volume.
 */
object AudioLevel {
    const val FLOOR_DB = -60.0
    const val FULL_SCALE_PCM16 = 32_768.0
    private const val DECIBELS_PER_LOG10 = 20.0

    /** Root-mean-square of the first [count] samples, in PCM16 units. */
    fun pcm16Rms(samples: ShortArray, count: Int = samples.size): Double {
        require(count in 0..samples.size) { "count must be within the sample array" }
        if (count == 0) return 0.0
        var sumSquares = 0.0
        for (index in 0 until count) {
            val sample = samples[index].toDouble()
            sumSquares += sample * sample
        }
        return kotlin.math.sqrt(sumSquares / count)
    }

    /** Maps PCM16 RMS to `0f..1f`; silence and sub-floor noise map to 0. */
    fun normalizedFromPcm16Rms(rms: Double): Float {
        if (rms <= 0.0) return 0f
        val decibels = DECIBELS_PER_LOG10 * log10(rms / FULL_SCALE_PCM16)
        val normalized = (decibels - FLOOR_DB) / -FLOOR_DB
        return normalized.coerceIn(0.0, 1.0).toFloat()
    }

    fun normalizedFromSamples(samples: ShortArray, count: Int = samples.size): Float =
        normalizedFromPcm16Rms(pcm16Rms(samples, count))
}
