package com.sabbeh.core.scheduler

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * A study day starts at a configurable hour, so reviews after midnight but
 * before that hour still belong to the previous day.
 */
object StudyDay {
    fun of(instant: Instant, dayStartHour: Int, zone: ZoneId): LocalDate {
        val local = instant.atZone(zone)
        return if (local.hour <
            dayStartHour
        ) {
            local.toLocalDate().minusDays(1)
        } else {
            local.toLocalDate()
        }
    }

    fun start(day: LocalDate, dayStartHour: Int, zone: ZoneId): ZonedDateTime =
        day.atTime(LocalTime.of(dayStartHour, 0)).atZone(zone)

    fun end(day: LocalDate, dayStartHour: Int, zone: ZoneId): ZonedDateTime =
        start(day.plusDays(1), dayStartHour, zone)

    /** Evening due time for the step that targets the same study evening. */
    fun eveningDue(now: Instant, settings: SchedulerSettings, zone: ZoneId): Instant {
        val day = of(now, settings.dayStartHour, zone)
        val evening = day.atTime(LocalTime.of(settings.eveningHour, 0)).atZone(zone)
        return if (evening.toInstant() > now) {
            evening.toInstant()
        } else {
            val fallback = now.plusSeconds(TWO_HOURS_SECONDS)
            minOf(fallback, end(day, settings.dayStartHour, zone).toInstant())
        }
    }

    private const val TWO_HOURS_SECONDS = 2 * 3_600L
}
