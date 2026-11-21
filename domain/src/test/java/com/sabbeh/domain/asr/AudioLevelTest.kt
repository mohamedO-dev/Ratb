package com.sabbeh.domain.asr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AudioLevelTest {
    @Test
    fun `silent PCM yields zero`() {
        assertEquals(0.0, AudioLevel.pcm16Rms(shortArrayOf(0, 0, 0)), 0.0001)
        assertEquals(0f, AudioLevel.normalizedFromSamples(shortArrayOf(0, 0, 0)), 0.0001f)
    }

    @Test
    fun `rms of a constant signal is its absolute amplitude`() {
        assertEquals(1_000.0, AudioLevel.pcm16Rms(shortArrayOf(1_000, 1_000, -1_000)), 0.0001)
    }

    @Test
    fun `rms only considers the requested prefix`() {
        assertEquals(
            AudioLevel.pcm16Rms(shortArrayOf(3, 4)),
            AudioLevel.pcm16Rms(shortArrayOf(3, 4, 30_000, 30_000), count = 2),
            0.0001
        )
    }

    @Test
    fun `full scale maps to one and the floor maps to zero`() {
        assertEquals(1f, AudioLevel.normalizedFromPcm16Rms(32_768.0), 0.0001f)
        assertEquals(0f, AudioLevel.normalizedFromPcm16Rms(32.768), 0.0001f)
    }

    @Test
    fun `half scale is about minus six decibels`() {
        assertEquals(0.8997f, AudioLevel.normalizedFromPcm16Rms(16_384.0), 0.0002f)
    }

    @Test
    fun `levels are clamped and negative rms is not allowed`() {
        assertEquals(1f, AudioLevel.normalizedFromPcm16Rms(1_000_000.0), 0.0001f)
        assertEquals(0f, AudioLevel.normalizedFromPcm16Rms(-5.0), 0.0001f)
        assertThrows(IllegalArgumentException::class.java) {
            AudioLevel.pcm16Rms(shortArrayOf(1), count = 2)
        }
    }
}
