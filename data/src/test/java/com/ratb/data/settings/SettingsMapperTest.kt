package com.ratb.data.settings

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ratb.core.model.AppSettings
import com.ratb.core.model.AsrEngine
import com.ratb.core.model.HideLevel
import com.ratb.core.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsMapperTest {
    @Test
    fun `empty preferences produce defaults`() {
        assertEquals(AppSettings.Default, SettingsMapper.fromPreferences(emptyPreferences()))
    }

    @Test
    fun `round trip preserves settings`() {
        val settings =
            AppSettings(
                themeMode = ThemeMode.DARK,
                zekrFontSizeSp = 36,
                showTashkeel = false,
                defaultHideLevel = HideLevel.RANDOM_50,
                asrEngine = AsrEngine.NAWAH,
                asrModelId = "nawah-asr-60m-int8",
                asrMicDeviceId = 12,
                asrWifiOnly = false,
                saveRecordings = true,
                notificationsEnabled = false,
                onboardingCompleted = true
            )
        val preferences = mutablePreferencesOf()

        SettingsMapper.writeTo(preferences, settings)

        assertEquals(settings, SettingsMapper.fromPreferences(preferences))
    }

    @Test
    fun `invalid values fall back safely and font size is clamped`() {
        val preferences =
            mutablePreferencesOf(
                stringPreferencesKey("theme_mode") to "NOT_A_THEME",
                stringPreferencesKey("default_hide_level") to "NOT_A_LEVEL",
                stringPreferencesKey("asr_engine") to "NOT_AN_ENGINE",
                androidx.datastore.preferences.core
                    .intPreferencesKey("zekr_font_size_sp") to 999
            )

        val settings = SettingsMapper.fromPreferences(preferences)

        assertEquals(AppSettings.Default.themeMode, settings.themeMode)
        assertEquals(AppSettings.Default.defaultHideLevel, settings.defaultHideLevel)
        assertEquals(AppSettings.Default.asrEngine, settings.asrEngine)
        assertEquals(AppSettings.MAX_FONT_SIZE_SP, settings.zekrFontSizeSp)
        assertEquals(AppSettings.Default.asrModelId, settings.asrModelId)
        assertEquals(AppSettings.Default.asrWifiOnly, settings.asrWifiOnly)
    }

    @Test
    fun `the old 50 sp default migrates to the new default`() {
        val preferences =
            mutablePreferencesOf(
                androidx.datastore.preferences.core
                    .intPreferencesKey("zekr_font_size_sp") to 50
            )

        assertEquals(
            AppSettings.DEFAULT_FONT_SIZE_SP,
            SettingsMapper.fromPreferences(preferences).zekrFontSizeSp
        )
    }

    @Test
    fun `stored whisper preferences migrate to Nawah`() {
        val preferences =
            mutablePreferencesOf(
                stringPreferencesKey("asr_engine") to "WHISPER",
                stringPreferencesKey("asr_model_id") to "whisper-small-q5_1"
            )

        val settings = SettingsMapper.fromPreferences(preferences)

        assertEquals(AsrEngine.NAWAH, settings.asrEngine)
        assertEquals(AppSettings.DEFAULT_ASR_MODEL_ID, settings.asrModelId)
    }

    @Test
    fun `stored Quran ASR preferences migrate to Nawah`() {
        val preferences =
            mutablePreferencesOf(
                stringPreferencesKey("asr_engine") to "QURAN_ASR",
                stringPreferencesKey("asr_model_id") to "quran-asr-small-int8"
            )

        val settings = SettingsMapper.fromPreferences(preferences)

        assertEquals(AsrEngine.NAWAH, settings.asrEngine)
        assertEquals(AppSettings.DEFAULT_ASR_MODEL_ID, settings.asrModelId)
    }

    @Test
    fun `stored system engine preferences migrate to Nawah`() {
        val preferences =
            mutablePreferencesOf(
                stringPreferencesKey("asr_engine") to "SYSTEM"
            )

        assertEquals(
            AsrEngine.NAWAH,
            SettingsMapper.fromPreferences(preferences).asrEngine
        )
    }

    @Test
    fun `stored Vosk preferences migrate to Nawah`() {
        val preferences =
            mutablePreferencesOf(
                stringPreferencesKey("asr_engine") to "VOSK",
                stringPreferencesKey("asr_model_id") to "vosk-ar-mgb2-0.4"
            )

        val settings = SettingsMapper.fromPreferences(preferences)

        assertEquals(AsrEngine.NAWAH, settings.asrEngine)
        assertEquals(AppSettings.DEFAULT_ASR_MODEL_ID, settings.asrModelId)
    }

    @Test
    fun `blank ASR model id is sanitized on read`() {
        val preferences =
            mutablePreferencesOf(
                stringPreferencesKey("asr_model_id") to ""
            )

        assertEquals(
            AppSettings.DEFAULT_ASR_MODEL_ID,
            SettingsMapper.fromPreferences(preferences).asrModelId
        )
    }
}
