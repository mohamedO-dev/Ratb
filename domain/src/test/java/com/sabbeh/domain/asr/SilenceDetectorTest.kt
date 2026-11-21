package com.sabbeh.domain.asr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SilenceDetectorTest {
    private fun detector(
        silenceMillis: Long = 2_500,
        maxMillis: Long = 90_000,
        threshold: Float = 0.35f
    ) = SilenceDetector(threshold, silenceMillis, maxMillis)

    @Test
    fun `quiet frames are ignored until speech starts`() {
        val detector = detector()

        repeat(20) {
            assertEquals(SilenceDetector.Signal.NONE, detector.onFrame(0.1f, FRAME_MS))
        }

        assertFalse(detector.hasSpeech)
        assertEquals(0, detector.elapsedMillis)
    }

    @Test
    fun `speech starts on the first frame above the threshold`() {
        val detector = detector()

        val signal = detector.onFrame(0.8f, FRAME_MS)

        assertEquals(SilenceDetector.Signal.SPEECH_STARTED, signal)
        assertTrue(detector.hasSpeech)
        assertEquals(FRAME_MS, detector.elapsedMillis)
    }

    @Test
    fun `level equal to the threshold counts as speech`() {
        val detector = detector(threshold = 0.35f)

        assertEquals(SilenceDetector.Signal.SPEECH_STARTED, detector.onFrame(0.35f, FRAME_MS))
    }

    @Test
    fun `silence ends the utterance exactly at the timeout`() {
        val detector = detector(silenceMillis = 2_500)
        detector.onFrame(0.8f, FRAME_MS)

        repeat(24) {
            assertEquals(SilenceDetector.Signal.NONE, detector.onFrame(0.05f, FRAME_MS))
        }
        assertEquals(2_400, detector.trailingSilenceMillis)

        assertEquals(SilenceDetector.Signal.SPEECH_ENDED, detector.onFrame(0.05f, FRAME_MS))
        assertTrue(detector.isFinished)
        assertEquals(2_500, detector.trailingSilenceMillis)
    }

    @Test
    fun `speech inside the silence window resets the trailing silence`() {
        val detector = detector(silenceMillis = 1_000)
        detector.onFrame(0.8f, FRAME_MS)
        repeat(5) { detector.onFrame(0.05f, FRAME_MS) }
        assertEquals(500, detector.trailingSilenceMillis)

        detector.onFrame(0.9f, FRAME_MS)
        assertEquals(0, detector.trailingSilenceMillis)

        repeat(9) { detector.onFrame(0.05f, FRAME_MS) }
        assertEquals(SilenceDetector.Signal.SPEECH_ENDED, detector.onFrame(0.05f, FRAME_MS))
    }

    @Test
    fun `maximum utterance length wins over the silence timeout`() {
        val detector = detector(silenceMillis = 1_000, maxMillis = 1_000)
        detector.onFrame(0.8f, FRAME_MS)

        var signal: SilenceDetector.Signal = SilenceDetector.Signal.NONE
        repeat(10) {
            val next = detector.onFrame(0.8f, FRAME_MS)
            if (next != SilenceDetector.Signal.NONE) signal = next
        }

        assertEquals(SilenceDetector.Signal.MAX_DURATION_REACHED, signal)
        assertTrue(detector.isFinished)
    }

    @Test
    fun `constant speech stops at ninety seconds`() {
        val detector = detector(maxMillis = 90_000)
        detector.onFrame(0.8f, FRAME_MS)

        repeat(898) { detector.onFrame(0.8f, FRAME_MS) }
        assertEquals(SilenceDetector.Signal.MAX_DURATION_REACHED, detector.onFrame(0.8f, FRAME_MS))

        assertEquals(90_000, detector.elapsedMillis)
    }

    @Test
    fun `a finished detector stays quiet until reset`() {
        val detector = detector(silenceMillis = 1_000)
        detector.onFrame(0.8f, FRAME_MS)
        repeat(10) { detector.onFrame(0.05f, FRAME_MS) }
        assertTrue(detector.isFinished)

        repeat(10) {
            assertEquals(SilenceDetector.Signal.NONE, detector.onFrame(0.9f, FRAME_MS))
        }

        detector.reset()

        assertFalse(detector.hasSpeech)
        assertFalse(detector.isFinished)
        assertEquals(0, detector.elapsedMillis)
        assertEquals(SilenceDetector.Signal.SPEECH_STARTED, detector.onFrame(0.9f, FRAME_MS))
    }

    @Test
    fun `invalid configuration is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { SilenceDetector(0f) }
        assertThrows(IllegalArgumentException::class.java) { SilenceDetector(1f) }
        assertThrows(IllegalArgumentException::class.java) {
            SilenceDetector(silenceTimeoutMillis = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SilenceDetector(maxUtteranceMillis = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SilenceDetector().onFrame(0.5f, 0)
        }
    }

    private companion object {
        const val FRAME_MS = 100L
    }
}
