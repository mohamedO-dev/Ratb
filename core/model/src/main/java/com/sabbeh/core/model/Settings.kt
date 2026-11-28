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
    NAWAH,
    SYSTEM
}

/** User-facing settings, including the scheduler caps and study-day boundary. */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val zekrFontSizeSp: Int = 50,
    val showTashkeel: Boolean = true,
    val defaultHideLevel: HideLevel = HideLevel.SHOW_ALL,
    val playbackSpeed: Float = 1.0f,
    val asrEngine: AsrEngine = AsrEngine.NAWAH,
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
        const val MAX_FONT_SIZE_SP = 90
        const val MIN_UI_FONT_SCALE = 0.7f
        const val UI_FONT_SCALE_PER_SP = 0.01f
        const val MIN_PLAYBACK_SPEED = 0.5f
        const val MAX_PLAYBACK_SPEED = 2.0f
        const val DEFAULT_ASR_MODEL_ID = "nawah-asr-60m-int8"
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

        /** Whisper was removed; stored ids must not point at a missing model. */
        private val LEGACY_ASR_MODEL_IDS = setOf(
            "whisper-small-q5_1",
            "whisper-base-q5_1",
            "whisper-tiny-q5_1"
        )

        val Default = AppSettings()
    }

    /**
     * Uniform scale for the whole app typography: 0.7 at the smallest font
     * setting up to 1.4 at the largest, with 1.0 around 50 sp.
     */
    val uiFontScale: Float
        get() = MIN_UI_FONT_SCALE +
            (zekrFontSizeSp - MIN_FONT_SIZE_SP) * UI_FONT_SCALE_PER_SP

    fun sanitized(): AppSettings = copy(
        zekrFontSizeSp = zekrFontSizeSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP),
        playbackSpeed = playbackSpeed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED),
        asrModelId = asrModelId
            .ifBlank { DEFAULT_ASR_MODEL_ID }
            .let { if (it in LEGACY_ASR_MODEL_IDS) DEFAULT_ASR_MODEL_ID else it },
        newPerDay = newPerDay.coerceIn(0, MAX_NEW_PER_DAY),
        reviewsPerDay = reviewsPerDay.coerceIn(0, MAX_REVIEWS_PER_DAY),
        dayStartHour = dayStartHour.coerceIn(MIN_DAY_START_HOUR, MAX_DAY_START_HOUR),
        reminderHour = reminderHour.coerceIn(MIN_HOUR, MAX_HOUR)
    )
}
