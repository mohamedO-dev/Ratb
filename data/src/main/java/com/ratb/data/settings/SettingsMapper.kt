package com.ratb.data.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ratb.core.model.AppSettings

internal object SettingsMapper {
    private val THEME = stringPreferencesKey("theme_mode")
    private val FONT_SIZE = intPreferencesKey("zekr_font_size_sp")
    private val SHOW_TASHKEEL = booleanPreferencesKey("show_tashkeel")
    private val HIDE_LEVEL = stringPreferencesKey("default_hide_level")
    private val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
    private val ASR_ENGINE = stringPreferencesKey("asr_engine")
    private val ASR_MODEL_ID = stringPreferencesKey("asr_model_id")
    private val ASR_MIC_DEVICE_ID = intPreferencesKey("asr_mic_device_id")
    private val ASR_WIFI_ONLY = booleanPreferencesKey("asr_wifi_only")
    private val SAVE_RECORDINGS = booleanPreferencesKey("save_recordings")
    private val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
    private val NEW_PER_DAY = intPreferencesKey("new_per_day")
    private val REVIEWS_PER_DAY = intPreferencesKey("reviews_per_day")
    private val DAY_START_HOUR = intPreferencesKey("day_start_hour")
    private val REMINDER_HOUR = intPreferencesKey("reminder_hour")
    private val ONBOARDING = booleanPreferencesKey("onboarding_completed")

    fun fromPreferences(preferences: Preferences): AppSettings {
        val defaults = AppSettings.Default
        return AppSettings(
            themeMode = preferences[THEME].toEnumOrDefault(defaults.themeMode),
            zekrFontSizeSp = preferences[FONT_SIZE].migrateFontSize(defaults.zekrFontSizeSp),
            showTashkeel = preferences[SHOW_TASHKEEL] ?: defaults.showTashkeel,
            defaultHideLevel = preferences[HIDE_LEVEL].toEnumOrDefault(defaults.defaultHideLevel),
            playbackSpeed = preferences[PLAYBACK_SPEED] ?: defaults.playbackSpeed,
            asrEngine = preferences[ASR_ENGINE].toEnumOrDefault(defaults.asrEngine),
            asrModelId = preferences[ASR_MODEL_ID] ?: defaults.asrModelId,
            asrMicDeviceId = preferences[ASR_MIC_DEVICE_ID] ?: defaults.asrMicDeviceId,
            asrWifiOnly = preferences[ASR_WIFI_ONLY] ?: defaults.asrWifiOnly,
            saveRecordings = preferences[SAVE_RECORDINGS] ?: defaults.saveRecordings,
            notificationsEnabled = preferences[NOTIFICATIONS] ?: defaults.notificationsEnabled,
            newPerDay = preferences[NEW_PER_DAY] ?: defaults.newPerDay,
            reviewsPerDay = preferences[REVIEWS_PER_DAY] ?: defaults.reviewsPerDay,
            dayStartHour = preferences[DAY_START_HOUR] ?: defaults.dayStartHour,
            reminderHour = preferences[REMINDER_HOUR] ?: defaults.reminderHour,
            onboardingCompleted = preferences[ONBOARDING] ?: defaults.onboardingCompleted
        ).sanitized()
    }

    fun writeTo(preferences: MutablePreferences, settings: AppSettings) {
        val sanitized = settings.sanitized()
        preferences[THEME] = sanitized.themeMode.name
        preferences[FONT_SIZE] = sanitized.zekrFontSizeSp
        preferences[SHOW_TASHKEEL] = sanitized.showTashkeel
        preferences[HIDE_LEVEL] = sanitized.defaultHideLevel.name
        preferences[PLAYBACK_SPEED] = sanitized.playbackSpeed
        preferences[ASR_ENGINE] = sanitized.asrEngine.name
        preferences[ASR_MODEL_ID] = sanitized.asrModelId
        preferences[ASR_MIC_DEVICE_ID] = sanitized.asrMicDeviceId
        preferences[ASR_WIFI_ONLY] = sanitized.asrWifiOnly
        preferences[SAVE_RECORDINGS] = sanitized.saveRecordings
        preferences[NOTIFICATIONS] = sanitized.notificationsEnabled
        preferences[NEW_PER_DAY] = sanitized.newPerDay
        preferences[REVIEWS_PER_DAY] = sanitized.reviewsPerDay
        preferences[DAY_START_HOUR] = sanitized.dayStartHour
        preferences[REMINDER_HOUR] = sanitized.reminderHour
        preferences[ONBOARDING] = sanitized.onboardingCompleted
    }

    private inline fun <reified T : Enum<T>> String?.toEnumOrDefault(default: T): T =
        this?.let { value -> runCatching { enumValueOf<T>(value) }.getOrNull() } ?: default

    /**
     * 50 sp was the old default and is now outside the supported range. Treat
     * it as the new default instead of clamping it to the new maximum, so
     * existing installs get the more balanced reading size.
     */
    private fun Int?.migrateFontSize(default: Int): Int = when (this) {
        null -> default
        LEGACY_DEFAULT_FONT_SIZE_SP -> AppSettings.DEFAULT_FONT_SIZE_SP
        else -> this
    }

    private const val LEGACY_DEFAULT_FONT_SIZE_SP = 50
}
