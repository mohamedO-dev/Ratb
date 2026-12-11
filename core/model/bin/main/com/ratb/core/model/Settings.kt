package com.ratb.core.model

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
    NAWAH
}

/** User-facing settings, including the scheduler caps and study-day boundary. */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val zekrFontSizeSp: Int = DEFAULT_FONT_SIZE_SP,
    val showTashkeel: Boolean = true,
    val defaultHideLevel: HideLevel = HideLevel.SHOW_ALL,
    val playbackSpeed: Float = 1.0f,
    val asrEngine: AsrEngine = AsrEngine.NAWAH,
    val asrModelId: String = DEFAULT_ASR_MODEL_ID,
    val asrMicDeviceId: Int = DEFAULT_ASR_MIC_DEVICE_ID,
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
        const val DEFAULT_FONT_SIZE_SP = 24
        const val MIN_FONT_SIZE_SP = 18
        const val MAX_FONT_SIZE_SP = 40
        const val MIN_UI_FONT_SCALE = 0.97f
        const val MAX_UI_FONT_SCALE = 1.08f
        const val UI_FONT_SCALE_PER_SP = 0.005f
        const val MIN_PLAYBACK_SPEED = 0.5f
        const val MAX_PLAYBACK_SPEED = 2.0f
        const val DEFAULT_ASR_MODEL_ID = "nawah-asr-60m-int8"

        /** `AudioDeviceInfo.id` of the preferred input, or [DEFAULT_ASR_MIC_DEVICE_ID]. */
        const val DEFAULT_ASR_MIC_DEVICE_ID = -1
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

        /** Removed engines; stored ids must not point at a missing model. */
        private val LEGACY_ASR_MODEL_IDS = setOf(
            "whisper-small-q5_1",
            "whisper-base-q5_1",
            "whisper-tiny-q5_1",
            "vosk-small-ar-0.3",
            "vosk-ar-mgb2-0.4",
            "quran-asr-small-int8"
        )

        val Default = AppSettings()
    }

    /**
     * Gentle scale for the app typography: 0.97 at the smallest zekr size,
     * 1.0 at the default 24 sp, and 1.08 at the largest. Zekr text uses
     * [zekrFontSizeSp] directly, so it stays a readable step above UI copy
     * without overpowering it or letting the UI shrink or grow too far.
     */
    val uiFontScale: Float
        get() = (1f + (zekrFontSizeSp - DEFAULT_FONT_SIZE_SP) * UI_FONT_SCALE_PER_SP)
            .coerceIn(MIN_UI_FONT_SCALE, MAX_UI_FONT_SCALE)

    fun sanitized(): AppSettings = copy(
        zekrFontSizeSp = zekrFontSizeSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP),
        playbackSpeed = playbackSpeed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED),
        asrEngine = if (asrEngine == AsrEngine.VOSK) AsrEngine.NAWAH else asrEngine,
        asrModelId = asrModelId
            .ifBlank { DEFAULT_ASR_MODEL_ID }
            .let { if (it in LEGACY_ASR_MODEL_IDS) DEFAULT_ASR_MODEL_ID else it },
        asrMicDeviceId = asrMicDeviceId.coerceAtLeast(DEFAULT_ASR_MIC_DEVICE_ID),
        newPerDay = newPerDay.coerceIn(0, MAX_NEW_PER_DAY),
        reviewsPerDay = reviewsPerDay.coerceIn(0, MAX_REVIEWS_PER_DAY),
        dayStartHour = dayStartHour.coerceIn(MIN_DAY_START_HOUR, MAX_DAY_START_HOUR),
        reminderHour = reminderHour.coerceIn(MIN_HOUR, MAX_HOUR)
    )
}
