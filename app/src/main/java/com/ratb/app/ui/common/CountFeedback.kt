package com.ratb.app.ui.common

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.ratb.app.R

/**
 * Short haptic and audible feedback for tap counters: one tick per counted
 * repetition and a double tick when the target is reached. Sound and vibration
 * fire together, so a repetition is confirmed even when the screen is not being
 * watched. The vibration no-ops on devices without a vibrator; the sound follows
 * the system sound-effects volume.
 */
class CountFeedback(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    private val vibrates: Boolean = vibrator?.hasVibrator() == true
    private val sound = CountSound.shared(context)

    fun tap() {
        vibrate(VibrationEffect.createOneShot(TAP_MS, TAP_AMPLITUDE))
        sound.playTick()
    }

    fun complete() {
        vibrate(VibrationEffect.createWaveform(COMPLETE_TIMINGS, COMPLETE_AMPLITUDES, -1))
        sound.playComplete()
    }

    private fun vibrate(effect: VibrationEffect) {
        if (vibrates) vibrator?.vibrate(effect)
    }

    private companion object {
        const val TAP_MS = 30L
        const val TAP_AMPLITUDE = 200
        val COMPLETE_TIMINGS = longArrayOf(0, 45, 95, 70)
        val COMPLETE_AMPLITUDES = intArrayOf(0, 210, 0, 255)
    }
}

/** Process-wide SoundPool for the two count sounds, preloaded on first use. */
private class CountSound private constructor(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val loaded = mutableSetOf<Int>()

    private val tick: Int
    private val complete: Int

    init {
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) loaded.add(sampleId)
        }
        tick = pool.load(context, R.raw.count_tick, 1)
        complete = pool.load(context, R.raw.count_complete, 1)
    }

    fun playTick() = play(tick)

    fun playComplete() = play(complete)

    private fun play(sampleId: Int) {
        if (sampleId !in loaded) return
        pool.play(sampleId, VOLUME, VOLUME, 1, 0, 1f)
    }

    companion object {
        private const val VOLUME = 0.65f

        @Volatile
        private var instance: CountSound? = null

        fun shared(context: Context): CountSound {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: CountSound(context.applicationContext).also { instance = it }
            }
        }
    }
}

@Composable
fun rememberCountFeedback(): CountFeedback {
    val context = LocalContext.current
    return remember(context) { CountFeedback(context) }
}
