package com.sabbeh.domain.asr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AsrSessionConfigTest {
    @Test
    fun `defaults match the plan`() {
        val config = AsrSessionConfig.Default

        assertEquals(16_000, config.sampleRateHz)
        assertEquals(1_500, config.silenceTimeoutMillis)
        assertEquals(90_000, config.maxUtteranceMillis)
    }

    @Test
    fun `sample rate outside the supported range is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            AsrSessionConfig(sampleRateHz = 7_999)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AsrSessionConfig(sampleRateHz = 48_001)
        }
    }

    @Test
    fun `silence timeout must fit inside the session limits`() {
        assertThrows(IllegalArgumentException::class.java) {
            AsrSessionConfig(silenceTimeoutMillis = 499)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AsrSessionConfig(silenceTimeoutMillis = 10_001)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AsrSessionConfig(silenceTimeoutMillis = 6_000, maxUtteranceMillis = 5_000)
        }
    }

    @Test
    fun `utterance limits are bounded`() {
        assertThrows(IllegalArgumentException::class.java) {
            AsrSessionConfig(maxUtteranceMillis = 4_999)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AsrSessionConfig(maxUtteranceMillis = 120_001)
        }
    }

    @Test
    fun `custom values inside the range are accepted`() {
        val config = AsrSessionConfig(
            sampleRateHz = 8_000,
            silenceTimeoutMillis = 3_000,
            maxUtteranceMillis = 30_000
        )

        assertEquals(8_000, config.sampleRateHz)
        assertEquals(3_000, config.silenceTimeoutMillis)
        assertEquals(30_000, config.maxUtteranceMillis)
    }
}
