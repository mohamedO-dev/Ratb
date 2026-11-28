package com.sabbeh.app.ui.common

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Short haptic feedback for tap counters. No-ops on devices without a vibrator
 * or when the system has vibration disabled.
 */
class TapVibrator(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    private val enabled: Boolean = vibrator?.hasVibrator() == true

    fun tap() {
        if (!enabled) return
        vibrator?.vibrate(VibrationEffect.createOneShot(TAP_MS, TAP_AMPLITUDE))
    }

    fun complete() {
        if (!enabled) return
        vibrator?.vibrate(
            VibrationEffect.createWaveform(COMPLETE_TIMINGS, COMPLETE_AMPLITUDES, -1)
        )
    }

    private companion object {
        const val TAP_MS = 18L
        const val TAP_AMPLITUDE = 140
        val COMPLETE_TIMINGS = longArrayOf(0, 40, 70, 60)
        val COMPLETE_AMPLITUDES = intArrayOf(0, 180, 0, 220)
    }
}

@Composable
fun rememberTapVibrator(): TapVibrator {
    val context = LocalContext.current
    return remember(context) { TapVibrator(context) }
}
