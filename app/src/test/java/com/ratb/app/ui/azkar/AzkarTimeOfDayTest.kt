package com.ratb.app.ui.azkar

import com.ratb.app.prayer.PrayerTimes
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class AzkarTimeOfDayTest {
    private val times = PrayerTimes(
        fajr = LocalTime.of(5, 0),
        sunrise = LocalTime.of(6, 30),
        dhuhr = LocalTime.of(12, 0),
        asr = LocalTime.of(15, 0),
        maghrib = LocalTime.of(18, 0),
        isha = LocalTime.of(19, 30)
    )
    private val zone = ZoneId.of("Africa/Cairo")

    @Test
    fun `fajr starts the morning`() {
        assertEquals(AzkarDayPhase.MORNING, phaseAt(5, 0))
    }

    @Test
    fun `before sunrise is morning`() {
        assertEquals(AzkarDayPhase.MORNING, phaseAt(5, 30))
    }

    @Test
    fun `after noon is still morning until asr`() {
        assertEquals(AzkarDayPhase.MORNING, phaseAt(12, 30))
        assertEquals(AzkarDayPhase.MORNING, phaseAt(14, 59))
    }

    @Test
    fun `asr starts the evening`() {
        assertEquals(AzkarDayPhase.EVENING, phaseAt(15, 0))
        assertEquals(AzkarDayPhase.EVENING, phaseAt(15, 30))
    }

    @Test
    fun `evening runs after maghrib and until fajr`() {
        assertEquals(AzkarDayPhase.EVENING, phaseAt(20, 0))
        assertEquals(AzkarDayPhase.EVENING, phaseAt(0, 30))
        assertEquals(AzkarDayPhase.EVENING, phaseAt(4, 59))
    }

    private fun phaseAt(hour: Int, minute: Int): AzkarDayPhase = AzkarTimeOfDay.phaseAt(
        ZonedDateTime.of(
            LocalDate.of(2026, 12, 5),
            LocalTime.of(hour, minute),
            zone
        ),
        times
    )
}
