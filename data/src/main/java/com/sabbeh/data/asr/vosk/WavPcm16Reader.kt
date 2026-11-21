package com.sabbeh.data.asr.vosk

import java.io.File

/**
 * Minimal RIFF/WAVE reader for the on-device transcription benchmark. Only
 * uncompressed PCM16 is accepted, which is what the evaluation tooling produces
 * with `ffmpeg -ac 1 -ar 16000 -c:a pcm_s16le`.
 */
@Suppress("MagicNumber") // Byte offsets and RIFF field widths are format constants.
object WavPcm16Reader {
    data class Audio(val sampleRateHz: Int, val channels: Int, val samples: ShortArray)

    fun read(file: File): Audio {
        val bytes = file.readBytes()
        require(bytes.size >= HEADER_MIN_BYTES) { "Not a WAV file" }
        require(asAscii(bytes, 0) == "RIFF" && asAscii(bytes, 8) == "WAVE") {
            "Not a RIFF/WAVE file"
        }

        var format = -1
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataStart = -1
        var dataSize = 0
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val chunkId = asAscii(bytes, offset)
            val chunkSize = littleEndianInt(bytes, offset + 4)
            val body = offset + 8
            when (chunkId) {
                "fmt " -> {
                    require(body + 16 <= bytes.size) { "Truncated fmt chunk" }
                    format = littleEndianShort(bytes, body)
                    channels = littleEndianShort(bytes, body + 2)
                    sampleRate = littleEndianInt(bytes, body + 4)
                    bitsPerSample = littleEndianShort(bytes, body + 14)
                }
                "data" -> {
                    dataStart = body
                    dataSize = minOf(chunkSize, bytes.size - body)
                }
            }
            offset = body + chunkSize + (chunkSize and 1)
        }

        require(format == FORMAT_PCM) { "Only PCM WAV is supported" }
        require(bitsPerSample == BITS_PER_SAMPLE) { "Only 16-bit WAV is supported" }
        require(channels > 0 && sampleRate > 0) { "Invalid WAV format" }
        require(dataStart >= 0 && dataSize > 0) { "WAV has no audio data" }

        val sampleCount = dataSize / BYTES_PER_SAMPLE
        val samples = ShortArray(sampleCount) { index ->
            littleEndianShort(bytes, dataStart + index * BYTES_PER_SAMPLE).toShort()
        }
        return Audio(sampleRateHz = sampleRate, channels = channels, samples = samples)
    }

    private fun asAscii(bytes: ByteArray, offset: Int): String =
        String(bytes, offset, 4, Charsets.US_ASCII)

    private fun littleEndianShort(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun littleEndianInt(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private const val HEADER_MIN_BYTES = 44
    private const val FORMAT_PCM = 1
    private const val BITS_PER_SAMPLE = 16
    private const val BYTES_PER_SAMPLE = 2
}
