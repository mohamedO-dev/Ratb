package com.ratb.app.notifications

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.ratb.app.prayer.PrayerTimesCalculator
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Schedules the after-Isha Surah Al-Mulk reminder. The initial delay targets
 * today's Isha plus a few minutes (or tomorrow's when Isha has passed). The
 * nightly periodic work re-syncs whenever the app starts, so seasonal shifts in
 * Isha time are picked up.
 */
object SurahMulkReminderScheduler {
    private const val WORK_NAME = "surah_mulk_nightly_reminder"
    private const val REMINDER_DELAY_MINUTES = 5L

    fun sync(context: Context, enabled: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val now = ZonedDateTime.now()
        val times = PrayerTimesCalculator.forDateTime(now)
        var next = now.toLocalDate()
            .atTime(times.isha)
            .atZone(now.zone)
            .plusMinutes(REMINDER_DELAY_MINUTES)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next)
        val request = PeriodicWorkRequestBuilder<SurahMulkReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay.toMinutes().coerceAtLeast(0), TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
