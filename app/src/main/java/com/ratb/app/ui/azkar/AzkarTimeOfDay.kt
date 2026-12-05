package com.ratb.app.ui.azkar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ratb.app.prayer.PrayerTimes
import com.ratb.app.prayer.PrayerTimesCalculator
import java.time.ZonedDateTime
import kotlinx.coroutines.delay

/** Which side of the day the morning/evening hero should reflect. */
enum class AzkarDayPhase {
    MORNING,
    EVENING,
    NIGHT
}

/**
 * Chooses the hero phase from the local solar day: morning until Dhuhr, evening
 * until Maghrib, and night afterwards. This keeps "morning azkar" visible before
 * sunrise and "evening azkar" visible before Maghrib, as requested, while the
 * rest of the afternoon still reads as evening.
 */
object AzkarTimeOfDay {
    fun phaseAt(
        now: ZonedDateTime,
        times: PrayerTimes = PrayerTimesCalculator.forDateTime(now)
    ): AzkarDayPhase {
        val time = now.toLocalTime()
        return when {
            time.isBefore(times.dhuhr) -> AzkarDayPhase.MORNING
            time.isBefore(times.maghrib) -> AzkarDayPhase.EVENING
            else -> AzkarDayPhase.NIGHT
        }
    }

    fun phaseNow(): AzkarDayPhase = phaseAt(ZonedDateTime.now())
}

/**
 * Re-reads the phase once a minute so the hero switches while the screen stays
 * open across Dhuhr or Maghrib.
 */
@Composable
internal fun rememberAzkarDayPhase(): AzkarDayPhase {
    var phase by remember { mutableStateOf(AzkarTimeOfDay.phaseNow()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(PHASE_REFRESH_INTERVAL_MS)
            phase = AzkarTimeOfDay.phaseNow()
        }
    }
    return phase
}

private const val PHASE_REFRESH_INTERVAL_MS = 60_000L
