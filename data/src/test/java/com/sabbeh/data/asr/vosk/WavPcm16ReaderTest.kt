package com.sabbeh.data.asr.vosk

import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WavPcm16ReaderTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `reads mono 16 kHz PCM16 samples`() {
        val samples = shortArrayOf(0, 1, -1, 32_767, -32_768)
        val file = wavFile(samples, channels = 1)

        val audio = WavPcm16Reader.read(file)

        assertEquals(16_000, audio.sampleRateHz)
        assertEquals(1, audio.channels)
        assertEquals(samples.toList(), audio.samples.toList())
    }

    @Test
    fun `keeps stereo channel count for the caller to reject`() {
        val file = wavFile(shortArrayOf(1, 2, 3, 4), channels = 2)

        assertEquals(2, WavPcm16Reader.read(file).channels)
    }

    @Test
    fun `rejects non-WAV bytes`() {
        val file = File(temp.root, "not.wav").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }

        assertThrows(IllegalArgumentException::class.java) { WavPcm16Reader.read(file) }
    }

    @Test
    fun `rejects a truncated data chunk`() {
        val file = wavFile(shortArrayOf(1, 2, 3)).apply {
            val bytes = readBytes()
            writeBytes(bytes.copyOf(bytes.size - 2))
        }

        val audio = WavPcm16Reader.read(file)
        assertEquals(2, audio.samples.size)
    }

    private fun wavFile(samples: ShortArray, channels: Int = 1): File {
        val dataSize = samples.size * 2
        val output = ByteArrayOutputStream()
        fun ascii(value: String) = output.write(value.toByteArray(Charsets.US_ASCII))
        fun int(value: Int) {
            output.write(value and 0xFF)
            output.write((value shr 8) and 0xFF)
            output.write((value shr 16) and 0xFF)
            output.write((value shr 24) and 0xFF)
        }
        fun short(value: Int) {
            output.write(value and 0xFF)
            output.write((value shr 8) and 0xFF)
        }

        ascii("RIFF")
        int(36 + dataSize)
        ascii("WAVE")
        ascii("fmt ")
        int(16)
        short(1)
        short(channels)
        int(16_000)
        int(16_000 * channels * 2)
        short(channels * 2)
        short(16)
        ascii("data")
        int(dataSize)
        samples.forEach { short(it.toInt()) }

        return File(temp.root, "audio.wav").apply { writeBytes(output.toByteArray()) }
    }
}
