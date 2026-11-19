package com.sabbeh.domain.audio

/**
 * Pure repeat state machine for one zekr playback.
 *
 * A playback completion is counted as one full pass over the zekr audio. The
 * controller asks the player to replay until the requested number of passes has
 * been reached.
 */
class RepeatController(targetRepeats: Int = 1) {
    var targetRepeats: Int = normalizeTarget(targetRepeats)
        private set

    var completedRepeats: Int = 0
        private set

    val isComplete: Boolean
        get() = completedRepeats >= targetRepeats

    val currentIteration: Int
        get() = (completedRepeats + 1).coerceAtMost(targetRepeats)

    fun reset(newTarget: Int = targetRepeats) {
        targetRepeats = normalizeTarget(newTarget)
        completedRepeats = 0
    }

    fun updateTarget(newTarget: Int) {
        targetRepeats = normalizeTarget(newTarget)
    }

    fun onPlaybackCompleted(): RepeatAction {
        completedRepeats = (completedRepeats + 1).coerceAtMost(targetRepeats)
        return if (completedRepeats < targetRepeats) RepeatAction.REPLAY else RepeatAction.FINISHED
    }

    private fun normalizeTarget(target: Int): Int = target.coerceAtLeast(MIN_REPEATS)

    companion object {
        const val MIN_REPEATS = 1
    }
}

enum class RepeatAction {
    REPLAY,
    FINISHED
}
