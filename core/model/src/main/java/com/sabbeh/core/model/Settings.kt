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

/**
 * User-facing settings that are not scheduler-specific. Scheduler settings will
 * be added with the ReviewScheduler milestone and validated the same way.
 */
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
    val onboardingCompleted: Boolean = false
) {
    companion object {
        const val MIN_FONT_SIZE_SP = 20
        const val MAX_FONT_SIZE_SP = 48
        const val MIN_PLAYBACK_SPEED = 0.5f
        const val MAX_PLAYBACK_SPEED = 2.0f
        const val DEFAULT_ASR_MODEL_ID = "whisper-small-q5_1"

        val Default = AppSettings()
    }

    fun sanitized(): AppSettings = copy(
        zekrFontSizeSp = zekrFontSizeSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP),
        playbackSpeed = playbackSpeed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED),
        asrModelId = asrModelId.ifBlank { DEFAULT_ASR_MODEL_ID }
    )
}
