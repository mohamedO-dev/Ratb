package com.ratb.data.asr.capture

/**
 * Growable short buffer for one utterance. It avoids boxing every PCM sample
 * while still producing an exact snapshot for the on-device decoders.
 */
class PcmBuffer(initialCapacity: Int = INITIAL_CAPACITY) {
    private var samples = ShortArray(initialCapacity.coerceAtLeast(1))
    var size: Int = 0
        private set

    val isEmpty: Boolean
        get() = size == 0

    fun append(source: ShortArray, count: Int = source.size) {
        require(count in 0..source.size) { "count is outside the sample array" }
        if (count == 0) return
        ensureCapacity(size + count)
        source.copyInto(samples, destinationOffset = size, startIndex = 0, endIndex = count)
        size += count
    }

    fun snapshot(): ShortArray = samples.copyOf(size)

    /** Drops the buffered audio so the buffer can be reused for a new utterance. */
    fun clear() {
        size = 0
    }

    /** Latest [durationMillis] of audio, for live partial decodes. */
    fun tail(durationMillis: Long, sampleRateHz: Int): ShortArray {
        if (size == 0 || sampleRateHz <= 0 || durationMillis <= 0) return ShortArray(0)
        val requested = durationMillis * sampleRateHz / MILLIS_PER_SECOND
        val start = (size - requested.coerceAtMost(size.toLong())).toInt()
        return samples.copyOfRange(start, size)
    }

    fun durationMillis(sampleRateHz: Int): Long =
        if (sampleRateHz <= 0) 0 else size * MILLIS_PER_SECOND / sampleRateHz

    private fun ensureCapacity(required: Int) {
        if (required <= samples.size) return
        var capacity = samples.size
        while (capacity < required) {
            capacity *= GROWTH_FACTOR
        }
        samples = samples.copyOf(capacity)
    }

    private companion object {
        const val INITIAL_CAPACITY = 16_000
        const val GROWTH_FACTOR = 2
        const val MILLIS_PER_SECOND = 1_000L
    }
}
