package com.sabbeh.data.asr.nawah

/**
 * Splits long utterances before they reach the encoder.
 *
 * Nawah is fast on short clips, but one 90 s encoder pass still allocates a
 * large feature matrix and keeps the decoder busy for a long time. Chunks are
 * capped at [MAX_CHUNK_MILLIS] with a short overlap so a word crossing a
 * boundary is still visible to at least one chunk. [merge] then removes the
 * duplicated words from the overlapping transcripts.
 */
internal object NawahAudioChunks {
    const val MAX_CHUNK_MILLIS = 20_000L
    const val OVERLAP_MILLIS = 500L

    fun split(pcm: ShortArray, sampleRateHz: Int): List<ShortArray> {
        if (pcm.isEmpty() || sampleRateHz <= 0) return listOf(pcm)

        val chunkSamples = samplesFor(MAX_CHUNK_MILLIS, sampleRateHz)
        return if (pcm.size <= chunkSamples) {
            listOf(pcm)
        } else {
            chunk(pcm, sampleRateHz, chunkSamples)
        }
    }

    /**
     * Joins chunk transcripts, removing the longest word suffix/prefix shared by
     * neighbouring chunks. Arabic text from Nawah is whitespace-tokenised.
     */
    fun merge(parts: List<String>): String {
        var merged = ""
        for (part in parts) {
            val next = part.trim()
            if (next.isEmpty()) continue
            merged = if (merged.isEmpty()) next else mergeTwo(merged, next)
        }
        return merged
    }

    private fun chunk(pcm: ShortArray, sampleRateHz: Int, chunkSamples: Int): List<ShortArray> {
        val overlapSamples = samplesFor(OVERLAP_MILLIS, sampleRateHz)
            .coerceAtMost(chunkSamples - 1)
        val chunks = mutableListOf<ShortArray>()
        var start = 0
        while (start < pcm.size) {
            val end = minOf(start + chunkSamples, pcm.size)
            chunks += pcm.copyOfRange(start, end)
            if (end == pcm.size) break
            start = end - overlapSamples
        }
        return chunks
    }

    private fun mergeTwo(left: String, right: String): String {
        val leftWords = left.split(WHITESPACE)
        val rightWords = right.split(WHITESPACE)
        // Never consume an entire chunk as "overlap": two identical short
        // chunks are more likely a real repetition than a duplicated decode.
        val maxOverlap = minOf(leftWords.size, rightWords.size) - 1
        val overlap = if (maxOverlap < 1) {
            0
        } else {
            (maxOverlap downTo 1).firstOrNull { size ->
                leftWords.takeLast(size) == rightWords.take(size)
            } ?: 0
        }
        return (leftWords + rightWords.drop(overlap)).joinToString(SPACE)
    }

    private fun samplesFor(millis: Long, sampleRateHz: Int): Int =
        (millis * sampleRateHz / MILLIS_PER_SECOND).toInt().coerceAtLeast(1)

    private val WHITESPACE = Regex("\\s+")
    private const val SPACE = " "
    private const val MILLIS_PER_SECOND = 1_000L
}
