package com.sabbeh.domain.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepeatControllerTest {
    @Test
    fun `single repeat finishes after one completed playback`() {
        val controller = RepeatController(targetRepeats = 1)

        assertEquals(1, controller.currentIteration)
        assertEquals(RepeatAction.FINISHED, controller.onPlaybackCompleted())
        assertEquals(1, controller.completedRepeats)
        assertTrue(controller.isComplete)
    }

    @Test
    fun `three repeats replay twice then finish`() {
        val controller = RepeatController(targetRepeats = 3)

        assertEquals(RepeatAction.REPLAY, controller.onPlaybackCompleted())
        assertEquals(1, controller.completedRepeats)
        assertEquals(2, controller.currentIteration)

        assertEquals(RepeatAction.REPLAY, controller.onPlaybackCompleted())
        assertEquals(2, controller.completedRepeats)
        assertEquals(3, controller.currentIteration)

        assertEquals(RepeatAction.FINISHED, controller.onPlaybackCompleted())
        assertEquals(3, controller.completedRepeats)
        assertEquals(3, controller.currentIteration)
        assertTrue(controller.isComplete)
    }

    @Test
    fun `extra completions never exceed the target`() {
        val controller = RepeatController(targetRepeats = 2)

        controller.onPlaybackCompleted()
        controller.onPlaybackCompleted()
        assertEquals(RepeatAction.FINISHED, controller.onPlaybackCompleted())

        assertEquals(2, controller.completedRepeats)
        assertTrue(controller.isComplete)
    }

    @Test
    fun `target below one is coerced to one`() {
        val controller = RepeatController(targetRepeats = 0)

        assertEquals(1, controller.targetRepeats)
        assertEquals(RepeatAction.FINISHED, controller.onPlaybackCompleted())
    }

    @Test
    fun `reset starts a new repeat cycle`() {
        val controller = RepeatController(targetRepeats = 2)
        controller.onPlaybackCompleted()
        controller.onPlaybackCompleted()
        assertTrue(controller.isComplete)

        controller.reset()

        assertEquals(0, controller.completedRepeats)
        assertEquals(2, controller.targetRepeats)
        assertFalse(controller.isComplete)
    }

    @Test
    fun `updating target after completion can finish immediately`() {
        val controller = RepeatController(targetRepeats = 3)
        controller.onPlaybackCompleted()
        controller.onPlaybackCompleted()

        controller.updateTarget(1)

        assertEquals(1, controller.targetRepeats)
        assertTrue(controller.isComplete)
    }
}
