package com.sabbeh.core.model

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class HideLevel {
    SHOW_ALL,
    RANDOM_25,
    RANDOM_50,
    RANDOM_75,
    HIDE_ALL,
    FIRST_WORD_HINT
}

enum class AsrEngine {
    VOSK,
    WHISPER,
    SYSTEM
}

/** User-facing settings, including the scheduler caps and study-day boundary. */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val zekrFontSizeSp: Int = 28,
    val showTashkeel: Boolean = true,
    val defaultHideLevel: HideLevel = HideLevel.SHOW_ALL,
    val playbackSpeed: Float = 1.0f,
    val asrEngine: AsrEngine = AsrEngine.WHISPER,
    val asrModelId: String = DEFAULT_ASR_MODEL_ID,
    val asrWifiOnly: Boolean = true,
    val saveRecordings: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val newPerDay: Int = DEFAULT_NEW_PER_DAY,
    val reviewsPerDay: Int = DEFAULT_REVIEWS_PER_DAY,
    val dayStartHour: Int = DEFAULT_DAY_START_HOUR,
    val reminderHour: Int = DEFAULT_REMINDER_HOUR,
    val onboardingCompleted: Boolean = false
) {
    companion object {
        const val MIN_FONT_SIZE_SP = 20
        const val MAX_FONT_SIZE_SP = 48
        const val MIN_PLAYBACK_SPEED = 0.5f
        const val MAX_PLAYBACK_SPEED = 2.0f
        const val DEFAULT_ASR_MODEL_ID = "whisper-small-q5_1"
        const val DEFAULT_NEW_PER_DAY = 5
        const val DEFAULT_REVIEWS_PER_DAY = 50
        const val DEFAULT_DAY_START_HOUR = 3
        const val DEFAULT_REMINDER_HOUR = 20
        const val MAX_NEW_PER_DAY = 100
        const val MAX_REVIEWS_PER_DAY = 500
        const val MIN_DAY_START_HOUR = 0
        const val MAX_DAY_START_HOUR = 12
        const val MIN_HOUR = 0
        const val MAX_HOUR = 23

        val Default = AppSettings()
    }

    fun sanitized(): AppSettings = copy(
        zekrFontSizeSp = zekrFontSizeSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP),
        playbackSpeed = playbackSpeed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED),
        asrModelId = asrModelId.ifBlank { DEFAULT_ASR_MODEL_ID },
        newPerDay = newPerDay.coerceIn(0, MAX_NEW_PER_DAY),
        reviewsPerDay = reviewsPerDay.coerceIn(0, MAX_REVIEWS_PER_DAY),
        dayStartHour = dayStartHour.coerceIn(MIN_DAY_START_HOUR, MAX_DAY_START_HOUR),
        reminderHour = reminderHour.coerceIn(MIN_HOUR, MAX_HOUR)
    )
}
