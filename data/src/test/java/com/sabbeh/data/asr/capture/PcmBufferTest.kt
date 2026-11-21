package com.sabbeh.data.asr.capture

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmBufferTest {
    @Test
    fun `a new buffer is empty`() {
        val buffer = PcmBuffer()

        assertTrue(buffer.isEmpty)
        assertEquals(0, buffer.size)
        assertArrayEquals(ShortArray(0), buffer.snapshot())
    }

    @Test
    fun `appends copy only the requested samples`() {
        val buffer = PcmBuffer()

        buffer.append(shortArrayOf(1, 2, 3, 4), count = 2)
        buffer.append(shortArrayOf(5), count = 0)
        buffer.append(shortArrayOf(6, 7))

        assertEquals(4, buffer.size)
        assertFalse(buffer.isEmpty)
        assertArrayEquals(shortArrayOf(1, 2, 6, 7), buffer.snapshot())
    }

    @Test
    fun `the buffer grows past its initial capacity`() {
        val buffer = PcmBuffer(initialCapacity = 2)

        buffer.append(shortArrayOf(1, 2, 3, 4, 5))

        assertEquals(5, buffer.size)
        assertArrayEquals(shortArrayOf(1, 2, 3, 4, 5), buffer.snapshot())
    }

    @Test
    fun `a snapshot is independent of later appends`() {
        val buffer = PcmBuffer()
        buffer.append(shortArrayOf(1, 2))

        val snapshot = buffer.snapshot()
        buffer.append(shortArrayOf(3))

        assertArrayEquals(shortArrayOf(1, 2), snapshot)
        assertArrayEquals(shortArrayOf(1, 2, 3), buffer.snapshot())
    }

    @Test
    fun `duration is derived from the sample rate`() {
        val buffer = PcmBuffer()
        buffer.append(ShortArray(16_000))

        assertEquals(1_000L, buffer.durationMillis(16_000))
        assertEquals(500L, buffer.durationMillis(32_000))
        assertEquals(0L, buffer.durationMillis(0))
        assertEquals(0L, PcmBuffer().durationMillis(16_000))
    }

    @Test
    fun `tail returns only the latest audio window`() {
        val buffer = PcmBuffer()
        buffer.append((1..16_000).map(Int::toShort).toShortArray())

        val lastHalfSecond = buffer.tail(durationMillis = 500, sampleRateHz = 16_000)

        assertEquals(8_000, lastHalfSecond.size)
        assertEquals(8_001.toShort(), lastHalfSecond.first())
        assertEquals(16_000.toShort(), lastHalfSecond.last())
    }

    @Test
    fun `tail clamps to the available audio`() {
        val buffer = PcmBuffer()
        buffer.append(shortArrayOf(7, 8, 9))

        assertArrayEquals(shortArrayOf(7, 8, 9), buffer.tail(5_000, 16_000))
        assertArrayEquals(ShortArray(0), buffer.tail(1_000, 0))
        assertArrayEquals(ShortArray(0), PcmBuffer().tail(1_000, 16_000))
    }

    @Test
    fun `invalid sample counts are rejected`() {
        val buffer = PcmBuffer()

        assertThrows(IllegalArgumentException::class.java) {
            buffer.append(shortArrayOf(1, 2), count = 3)
        }
        assertThrows(IllegalArgumentException::class.java) {
            buffer.append(shortArrayOf(1, 2), count = -1)
        }
    }
}
