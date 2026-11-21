package com.sabbeh.data.asr.capture

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Minimal streaming 16-bit PCM WAV writer. The header is reserved up front and
 * rewritten on [close], so a long utterance never needs to be buffered twice.
 */
class WavPcm16Writer(file: File, private val sampleRateHz: Int, private val channels: Int = 1) :
    Closeable {
    private val output: RandomAccessFile
    private var dataBytes: Long = 0
    private var closed = false

    init {
        require(sampleRateHz > 0) { "sampleRateHz must be positive" }
        require(channels > 0) { "channels must be positive" }
        file.parentFile?.mkdirs()
        output = RandomAccessFile(file, "rw").apply { setLength(0) }
        output.write(ByteArray(HEADER_BYTES))
    }

    fun append(samples: ShortArray, count: Int = samples.size) {
        check(!closed) { "Writer is closed" }
        require(count in 0..samples.size) { "count is outside the sample array" }
        if (count == 0) return

        val bytes = ByteArray(count * BYTES_PER_SAMPLE)
        var offset = 0
        for (index in 0 until count) {
            val sample = samples[index].toInt()
            bytes[offset++] = (sample and BYTE_MASK).toByte()
            bytes[offset++] = ((sample shr BITS_PER_BYTE) and BYTE_MASK).toByte()
        }
        output.write(bytes)
        dataBytes += bytes.size
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching {
            output.seek(0)
            output.write(header(dataBytes))
        }
        output.close()
    }

    private fun header(dataSize: Long): ByteArray {
        val byteRate = sampleRateHz * channels * BYTES_PER_SAMPLE
        val blockAlign = channels * BYTES_PER_SAMPLE
        val buffer = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt((HEADER_BYTES - RIFF_CHUNK_OVERHEAD_BYTES + dataSize).toInt())
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(FMT_CHUNK_BYTES)
        buffer.putShort(FORMAT_PCM.toShort())
        buffer.putShort(channels.toShort())
        buffer.putInt(sampleRateHz)
        buffer.putInt(byteRate)
        buffer.putShort(blockAlign.toShort())
        buffer.putShort(BITS_PER_SAMPLE.toShort())
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataSize.toInt())
        return buffer.array()
    }

    private companion object {
        const val HEADER_BYTES = 44
        const val FMT_CHUNK_BYTES = 16
        const val FORMAT_PCM: Short = 1
        const val BITS_PER_SAMPLE: Short = 16
        const val BYTES_PER_SAMPLE = 2
        const val BITS_PER_BYTE = 8
        const val BYTE_MASK = 0xFF
        const val RIFF_CHUNK_OVERHEAD_BYTES = 8
    }
}
