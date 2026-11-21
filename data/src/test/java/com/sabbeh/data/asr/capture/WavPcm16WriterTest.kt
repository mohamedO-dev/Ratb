package com.sabbeh.data.asr.capture

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WavPcm16WriterTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val samples = shortArrayOf(0, 1, -1, 32_767, -32_768)

    @Test
    fun `writes a valid mono PCM16 header and payload`() {
        val file = File(temp.root, "nested/audio.wav")

        WavPcm16Writer(file, sampleRateHz = 16_000).use { writer ->
            writer.append(samples)
        }

        val bytes = file.readBytes()
        val dataSize = samples.size * 2
        assertEquals(HEADER_BYTES + dataSize, bytes.size)
        assertEquals("RIFF", ascii(bytes, 0, 4))
        assertEquals(HEADER_BYTES - 8 + dataSize, int(bytes, 4))
        assertEquals("WAVE", ascii(bytes, 8, 4))
        assertEquals("fmt ", ascii(bytes, 12, 4))
        assertEquals(16, int(bytes, 16))
        assertEquals(1, short(bytes, 20))
        assertEquals(1, short(bytes, 22))
        assertEquals(16_000, int(bytes, 24))
        assertEquals(32_000, int(bytes, 28))
        assertEquals(2, short(bytes, 32))
        assertEquals(16, short(bytes, 34))
        assertEquals("data", ascii(bytes, 36, 4))
        assertEquals(dataSize, int(bytes, 40))
        samples.forEachIndexed { index, sample ->
            assertEquals(sample.toInt(), short(bytes, HEADER_BYTES + index * 2))
        }
    }

    @Test
    fun `appends only the requested prefix and ignores empty appends`() {
        val file = File(temp.root, "audio.wav")

        WavPcm16Writer(file, sampleRateHz = 8_000, channels = 2).use { writer ->
            writer.append(shortArrayOf(10, 20, 30), count = 2)
            writer.append(shortArrayOf(99), count = 0)
            writer.append(shortArrayOf(40), count = 1)
        }

        val bytes = file.readBytes()
        assertEquals(HEADER_BYTES + 3 * 2, bytes.size)
        assertEquals(10, short(bytes, HEADER_BYTES))
        assertEquals(20, short(bytes, HEADER_BYTES + 2))
        assertEquals(40, short(bytes, HEADER_BYTES + 4))
        assertEquals(2, short(bytes, 22))
        assertEquals(8_000 * 2 * 2, int(bytes, 28))
        assertEquals(4, short(bytes, 32))
    }

    @Test
    fun `an empty recording still gets a complete header`() {
        val file = File(temp.root, "empty.wav")

        WavPcm16Writer(file, sampleRateHz = 16_000).close()

        val bytes = file.readBytes()
        assertEquals(HEADER_BYTES, bytes.size)
        assertEquals(HEADER_BYTES - 8, int(bytes, 4))
        assertEquals(0, int(bytes, 40))
    }

    @Test
    fun `closing twice is harmless`() {
        val file = File(temp.root, "audio.wav")
        val writer = WavPcm16Writer(file, sampleRateHz = 16_000)

        writer.append(samples)
        writer.close()
        writer.close()

        assertTrue(file.isFile)
        assertEquals(HEADER_BYTES + samples.size * 2, file.length().toInt())
    }

    @Test
    fun `invalid sample counts are rejected`() {
        val file = File(temp.root, "audio.wav")
        WavPcm16Writer(file, sampleRateHz = 16_000).use { writer ->
            assertThrows(IllegalArgumentException::class.java) {
                writer.append(shortArrayOf(1, 2), count = 3)
            }
            assertThrows(IllegalArgumentException::class.java) {
                writer.append(shortArrayOf(1, 2), count = -1)
            }
        }
    }

    @Test
    fun `writing after close is rejected`() {
        val writer = WavPcm16Writer(File(temp.root, "audio.wav"), sampleRateHz = 16_000)
        writer.close()

        assertThrows(IllegalStateException::class.java) { writer.append(shortArrayOf(1)) }
    }

    @Test
    fun `invalid format arguments are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            WavPcm16Writer(File(temp.root, "bad.wav"), sampleRateHz = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            WavPcm16Writer(File(temp.root, "bad.wav"), sampleRateHz = 16_000, channels = 0)
        }
    }

    private fun ascii(bytes: ByteArray, offset: Int, length: Int): String =
        String(bytes, offset, length, Charsets.US_ASCII)

    private fun int(bytes: ByteArray, offset: Int): Int =
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(offset)

    private fun short(bytes: ByteArray, offset: Int): Int =
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getShort(offset).toInt()

    private companion object {
        const val HEADER_BYTES = 44
    }
}
