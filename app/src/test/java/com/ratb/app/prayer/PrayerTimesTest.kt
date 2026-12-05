package com.ratb.app.prayer

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerTimesTest {
    private val cairo = PrayerLocation(30.0444, 31.2357, ZoneId.of("Africa/Cairo"))

    @Test
    fun `cairo winter times match the expected window`() {
        val times = PrayerTimesCalculator.forDate(LocalDate.of(2026, 12, 5), cairo)

        assertWithinMinutes(LocalTime.of(5, 11), times.fajr)
        assertWithinMinutes(LocalTime.of(6, 36), times.sunrise)
        assertWithinMinutes(LocalTime.of(11, 45), times.dhuhr)
        assertWithinMinutes(LocalTime.of(14, 36), times.asr)
        assertWithinMinutes(LocalTime.of(16, 55), times.maghrib)
        assertWithinMinutes(LocalTime.of(18, 20), times.isha)
    }

    @Test
    fun `prayer times stay ordered through the day`() {
        val times = PrayerTimesCalculator.forDate(LocalDate.of(2026, 6, 21), cairo)

        assertTrue(times.fajr < times.sunrise)
        assertTrue(times.sunrise < times.dhuhr)
        assertTrue(times.dhuhr < times.asr)
        assertTrue(times.asr < times.maghrib)
        assertTrue(times.maghrib < times.isha)
    }

    private fun assertWithinMinutes(expected: LocalTime, actual: LocalTime) {
        val differenceMinutes = abs(expected.toSecondOfDay() - actual.toSecondOfDay()) / 60
        assertTrue(
            "expected $expected but was $actual",
            differenceMinutes <= TOLERANCE_MINUTES
        )
    }

    private companion object {
        const val TOLERANCE_MINUTES = 2
    }
}
