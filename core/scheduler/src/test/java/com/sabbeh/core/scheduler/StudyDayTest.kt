package com.sabbeh.core.scheduler

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class StudyDayTest {
    private val zone = ZoneId.of("Africa/Cairo")

    @Test
    fun `time before the day start belongs to the previous study day`() {
        val twoFiftyNine = Instant.parse("2026-11-20T00:59:00Z") // 02:59 Cairo

        val day = StudyDay.of(twoFiftyNine, 3, zone)

        assertEquals(LocalDate.of(2026, 11, 19), day)
    }

    @Test
    fun `time at the day start begins the new study day`() {
        val threeAm = Instant.parse("2026-11-20T01:00:00Z") // 03:00 Cairo

        val day = StudyDay.of(threeAm, 3, zone)

        assertEquals(LocalDate.of(2026, 11, 20), day)
    }

    @Test
    fun `evening due is later the same day`() {
        val morning = Instant.parse("2026-11-21T08:00:00Z") // 10:00 Cairo
        val settings = SchedulerSettings.Default

        val due = StudyDay.eveningDue(morning, settings, zone)

        assertEquals(Instant.parse("2026-11-21T18:00:00Z"), due)
    }

    @Test
    fun `evening due falls back to two hours when the evening has passed`() {
        val late = Instant.parse("2026-11-21T19:00:00Z") // 21:00 Cairo
        val settings = SchedulerSettings.Default

        val due = StudyDay.eveningDue(late, settings, zone)

        assertEquals(late.plusSeconds(7_200), due)
    }

    @Test
    fun `evening due is clamped to the end of the study day`() {
        val justBeforeEnd = Instant.parse("2026-11-21T00:30:00Z") // 02:30 Cairo
        val settings = SchedulerSettings.Default

        val due = StudyDay.eveningDue(justBeforeEnd, settings, zone)

        assertEquals(Instant.parse("2026-11-21T01:00:00Z"), due)
    }
}
