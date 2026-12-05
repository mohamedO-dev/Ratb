@file:Suppress("MagicNumber")

package com.ratb.app.prayer

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/** Local prayer times for one day, in the device's time zone. */
data class PrayerTimes(
    val fajr: LocalTime,
    val sunrise: LocalTime,
    val dhuhr: LocalTime,
    val asr: LocalTime,
    val maghrib: LocalTime,
    val isha: LocalTime
)

/**
 * Representative coordinates for the device's time zone. Using the time zone
 * instead of a location permission keeps the app permission-free; the values
 * are close enough for the morning/evening windows and the after-Isha nudge.
 */
data class PrayerLocation(val latitude: Double, val longitude: Double, val timeZone: ZoneId) {
    companion object {
        fun forZone(zone: ZoneId = ZoneId.systemDefault()): PrayerLocation {
            val known = ZONE_COORDINATES[zone.id]
            if (known != null) {
                return PrayerLocation(known.first, known.second, zone)
            }
            val offsetHours = zone.rules
                .getOffset(Instant.now())
                .totalSeconds / 3600.0
            return PrayerLocation(
                latitude = FALLBACK_LATITUDE,
                longitude = offsetHours * 15.0,
                timeZone = zone
            )
        }

        private const val FALLBACK_LATITUDE = 30.0

        /** A compact map of common zones to their main city coordinates. */
        private val ZONE_COORDINATES: Map<String, Pair<Double, Double>> = mapOf(
            "Africa/Cairo" to (30.0444 to 31.2357),
            "Africa/Alexandria" to (31.2001 to 29.9187),
            "Africa/Casablanca" to (33.5731 to -7.5898),
            "Africa/Algiers" to (36.7538 to 3.0588),
            "Africa/Tunis" to (36.8065 to 10.1815),
            "Africa/Tripoli" to (32.8872 to 13.1913),
            "Africa/Khartoum" to (15.5007 to 32.5599),
            "Africa/Nouakchott" to (18.0735 to -15.9582),
            "Africa/Dakar" to (14.7167 to -17.4677),
            "Africa/Bamako" to (12.6392 to -8.0029),
            "Africa/Mogadishu" to (2.0469 to 45.3182),
            "Africa/Djibouti" to (11.5721 to 43.1456),
            "Asia/Riyadh" to (24.7136 to 46.6753),
            "Asia/Dubai" to (25.2048 to 55.2708),
            "Asia/Qatar" to (25.2854 to 51.5310),
            "Asia/Kuwait" to (29.3759 to 47.9774),
            "Asia/Bahrain" to (26.2285 to 50.5860),
            "Asia/Muscat" to (23.5880 to 58.3829),
            "Asia/Amman" to (31.9539 to 35.9106),
            "Asia/Beirut" to (33.8938 to 35.5018),
            "Asia/Damascus" to (33.5138 to 36.2765),
            "Asia/Baghdad" to (33.3152 to 44.3661),
            "Asia/Aden" to (12.7855 to 45.0187),
            "Asia/Gaza" to (31.5017 to 34.4668),
            "Asia/Hebron" to (31.5326 to 35.0998),
            "Asia/Jerusalem" to (31.7683 to 35.2137),
            "Asia/Tehran" to (35.6892 to 51.3890),
            "Asia/Istanbul" to (41.0082 to 28.9784),
            "Asia/Karachi" to (24.8607 to 67.0011),
            "Asia/Kabul" to (34.5553 to 69.2075),
            "Asia/Tashkent" to (41.2995 to 69.2401),
            "Asia/Baku" to (40.4093 to 49.8671),
            "Asia/Kuala_Lumpur" to (3.1390 to 101.6869),
            "Asia/Jakarta" to (-6.2088 to 106.8456),
            "Europe/London" to (51.5074 to -0.1278),
            "Europe/Paris" to (48.8566 to 2.3522),
            "Europe/Berlin" to (52.5200 to 13.4050),
            "Europe/Amsterdam" to (52.3676 to 4.9041),
            "Europe/Stockholm" to (59.3293 to 18.0686),
            "Europe/Moscow" to (55.7558 to 37.6173),
            "America/New_York" to (40.7128 to -74.0060),
            "America/Chicago" to (41.8781 to -87.6298),
            "America/Denver" to (39.7392 to -104.9903),
            "America/Los_Angeles" to (34.0522 to -118.2437),
            "America/Toronto" to (43.6532 to -79.3832),
            "Australia/Sydney" to (-33.8688 to 151.2093),
            "Australia/Melbourne" to (-37.8136 to 144.9631),
            "UTC" to (30.0 to 0.0),
            "Etc/UTC" to (30.0 to 0.0)
        )
    }
}

/**
 * Offline solar prayer-time calculator (NOAA/Muslim World League angles).
 * It never touches the network or the location permission; the device time
 * zone and a representative coordinate are enough for a daily reminder.
 */
object PrayerTimesCalculator {
    fun forDate(date: LocalDate, location: PrayerLocation = PrayerLocation.forZone()): PrayerTimes {
        val zone = location.timeZone
        val offsetHours = zone.rules
            .getOffset(date.atTime(12, 0).atZone(zone).toInstant())
            .totalSeconds / 3600.0
        val julianDay = date.toEpochDay() + JULIAN_UNIX_EPOCH
        val daysSinceJ2000 = julianDay - JULIAN_J2000
        val meanAnomaly = Math.toRadians(
            normalizeDegrees(357.529 + 0.98560028 * daysSinceJ2000)
        )
        val meanLongitude = normalizeDegrees(280.459 + 0.98564736 * daysSinceJ2000)
        val eclipticLongitude = Math.toRadians(
            normalizeDegrees(
                meanLongitude +
                    1.915 * sin(meanAnomaly) +
                    0.020 * sin(2 * meanAnomaly)
            )
        )
        val obliquity = Math.toRadians(23.439 - 0.00000036 * daysSinceJ2000)
        val rightAscension = atan2(
            cos(obliquity) * sin(eclipticLongitude),
            cos(eclipticLongitude)
        )
        val declination = asin(sin(obliquity) * sin(eclipticLongitude))
        val equationOfTime = normalizeHours(
            meanLongitude / 15.0 - Math.toDegrees(rightAscension) / 15.0
        )
        val dhuhr = 12.0 + offsetHours - location.longitude / 15.0 - equationOfTime
        val latitude = Math.toRadians(location.latitude)

        fun hourAngle(angleDegrees: Double): Double {
            val angle = Math.toRadians(angleDegrees)
            val cosHourAngle =
                (sin(angle) - sin(latitude) * sin(declination)) /
                    (cos(latitude) * cos(declination))
            return Math.toDegrees(acos(cosHourAngle.coerceIn(-1.0, 1.0))) / 15.0
        }

        val asrAngle = Math.toDegrees(
            atan(1.0 / (SHADOW_FACTOR + tan(abs(latitude - declination))))
        )
        return PrayerTimes(
            fajr = toLocalTime(dhuhr - hourAngle(-FAJR_ANGLE)),
            sunrise = toLocalTime(dhuhr - hourAngle(-SUNRISE_ANGLE)),
            dhuhr = toLocalTime(dhuhr),
            asr = toLocalTime(dhuhr + hourAngle(asrAngle)),
            maghrib = toLocalTime(dhuhr + hourAngle(-SUNRISE_ANGLE)),
            isha = toLocalTime(dhuhr + hourAngle(-ISHA_ANGLE))
        )
    }

    fun forDateTime(dateTime: ZonedDateTime): PrayerTimes =
        forDate(dateTime.toLocalDate(), PrayerLocation.forZone(dateTime.zone))

    private fun normalizeDegrees(value: Double): Double = ((value % 360.0) + 360.0) % 360.0

    private fun normalizeHours(value: Double): Double {
        var hours = value
        while (hours > 12.0) hours -= 24.0
        while (hours < -12.0) hours += 24.0
        return hours
    }

    private fun toLocalTime(hours: Double): LocalTime {
        val minutesOfDay = ((hours * 60.0).roundToInt() % MINUTES_PER_DAY + MINUTES_PER_DAY) %
            MINUTES_PER_DAY
        return LocalTime.of(minutesOfDay / 60, minutesOfDay % 60)
    }

    private const val JULIAN_UNIX_EPOCH = 2440587.5
    private const val JULIAN_J2000 = 2451545.0
    private const val FAJR_ANGLE = 18.0
    private const val ISHA_ANGLE = 18.0
    private const val SUNRISE_ANGLE = 0.833
    private const val SHADOW_FACTOR = 1.0
    private const val MINUTES_PER_DAY = 24 * 60
}
