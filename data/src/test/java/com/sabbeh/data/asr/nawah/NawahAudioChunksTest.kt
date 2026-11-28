package com.sabbeh.data.asr.nawah

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NawahAudioChunksTest {
    @Test
    fun `short audio stays in one chunk`() {
        val pcm = ShortArray(16_000)

        val chunks = NawahAudioChunks.split(pcm, 16_000)

        assertEquals(1, chunks.size)
        assertEquals(pcm, chunks.single())
    }

    @Test
    fun `long audio is split with a fixed overlap`() {
        val sampleRate = 16_000
        val pcm = ShortArray(sampleRate * 45)

        val chunks = NawahAudioChunks.split(pcm, sampleRate)

        assertTrue(chunks.size > 1)
        val chunkSamples = (NawahAudioChunks.MAX_CHUNK_MILLIS * sampleRate / 1_000).toInt()
        val overlapSamples = (NawahAudioChunks.OVERLAP_MILLIS * sampleRate / 1_000).toInt()
        chunks.dropLast(1).forEach { chunk ->
            assertEquals(chunkSamples, chunk.size)
        }
        assertEquals(sampleRate * 45, chunks.sumOf { it.size } - overlapSamples * (chunks.size - 1))
    }

    @Test
    fun `merge removes duplicated words at a chunk boundary`() {
        val merged = NawahAudioChunks.merge(
            listOf("سبحان الله وبحمده", "وبحمده سبحان الله")
        )

        assertEquals("سبحان الله وبحمده سبحان الله", merged)
    }

    @Test
    fun `merge keeps repeated phrases that are not overlap`() {
        val merged = NawahAudioChunks.merge(
            listOf("سبحان الله", "سبحان الله")
        )

        assertEquals("سبحان الله سبحان الله", merged)
    }

    @Test
    fun `merge ignores blank chunks`() {
        assertEquals("سبحان الله", NawahAudioChunks.merge(listOf("", "سبحان الله", "  ")))
    }
}
