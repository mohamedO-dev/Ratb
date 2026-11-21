package com.sabbeh.core.scheduler

/** Validated knobs for [ReviewScheduler] and [SessionPlanner]. */
data class SchedulerSettings(
    val nearStepsMinutes: List<Long> = DEFAULT_NEAR_STEPS,
    val eveningHour: Int = DEFAULT_EVENING_HOUR,
    val dayStartHour: Int = DEFAULT_DAY_START_HOUR,
    val newPerDay: Int = DEFAULT_NEW_PER_DAY,
    val reviewsPerDay: Int = DEFAULT_REVIEWS_PER_DAY,
    val inSessionGap: Int = DEFAULT_IN_SESSION_GAP,
    val passThreshold: Int = DEFAULT_PASS_THRESHOLD,
    val masteredAfterDays: Int = DEFAULT_MASTERED_AFTER_DAYS,
    val intervalFuzzPercent: Int = DEFAULT_INTERVAL_FUZZ_PERCENT,
    val minEase: Double = MIN_EASE,
    val maxEase: Double = MAX_EASE
) {
    init {
        require(nearStepsMinutes.isNotEmpty()) { "At least one near step is required" }
        require(nearStepsMinutes.all { it > 0 }) { "Near steps must be positive" }
        require(nearStepsMinutes == nearStepsMinutes.sorted()) {
            "Near steps must be ascending"
        }
        require(eveningHour in MIN_HOUR..MAX_HOUR) { "eveningHour must be 0..23" }
        require(dayStartHour in MIN_HOUR..MAX_HOUR) { "dayStartHour must be 0..23" }
        require(newPerDay >= 0) { "newPerDay must not be negative" }
        require(reviewsPerDay >= 0) { "reviewsPerDay must not be negative" }
        require(inSessionGap >= 0) { "inSessionGap must not be negative" }
        require(passThreshold in MIN_PERCENT..MAX_PERCENT) { "passThreshold must be 0..100" }
        require(masteredAfterDays >= MIN_MASTERED_DAYS) { "masteredAfterDays must be at least 1" }
        require(intervalFuzzPercent in MIN_PERCENT..MAX_PERCENT) {
            "intervalFuzzPercent must be 0..100"
        }
        require(minEase in MIN_EASE_FLOOR..maxEase) {
            "minEase must be at least 1.0 and <= maxEase"
        }
        require(maxEase in minEase..MAX_EASE_CEILING) { "maxEase must be <= 5.0" }
    }

    companion object {
        val DEFAULT_NEAR_STEPS = listOf(1L, 10L, 60L)
        const val DEFAULT_EVENING_HOUR = 20
        const val DEFAULT_DAY_START_HOUR = 3
        const val DEFAULT_NEW_PER_DAY = 5
        const val DEFAULT_REVIEWS_PER_DAY = 50
        const val DEFAULT_IN_SESSION_GAP = 4
        const val DEFAULT_PASS_THRESHOLD = 85
        const val DEFAULT_MASTERED_AFTER_DAYS = 90
        const val DEFAULT_INTERVAL_FUZZ_PERCENT = 3
        const val MIN_EASE = 1.3
        const val MAX_EASE = 3.0
        const val MIN_HOUR = 0
        const val MAX_HOUR = 23
        const val MIN_PERCENT = 0
        const val MAX_PERCENT = 100
        const val MIN_MASTERED_DAYS = 1
        const val MIN_EASE_FLOOR = 1.0
        const val MAX_EASE_CEILING = 5.0

        val Default = SchedulerSettings()
    }
}
