package com.sabbeh.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AppSettingsTest {
    @Test
    fun `defaults are valid`() {
        val settings = AppSettings.Default.sanitized()

        assertEquals(AppSettings.Default, settings)
        assertEquals(ThemeMode.SYSTEM, settings.themeMode)
        assertEquals(HideLevel.SHOW_ALL, settings.defaultHideLevel)
        assertEquals(AsrEngine.VOSK, settings.asrEngine)
        assertEquals(1.0f, settings.playbackSpeed)
        assertEquals(AsrEngine.VOSK, settings.asrEngine)
        assertEquals(AppSettings.DEFAULT_ASR_MODEL_ID, settings.asrModelId)
        assertEquals(true, settings.asrWifiOnly)
        assertEquals(false, settings.saveRecordings)
    }

    @Test
    fun `font size is clamped to the supported range`() {
        assertEquals(
            AppSettings.MIN_FONT_SIZE_SP,
            AppSettings.Default
                .copy(zekrFontSizeSp = 4)
                .sanitized()
                .zekrFontSizeSp
        )
        assertEquals(
            AppSettings.MAX_FONT_SIZE_SP,
            AppSettings.Default
                .copy(zekrFontSizeSp = 100)
                .sanitized()
                .zekrFontSizeSp
        )
    }

    @Test
    fun `playback speed is clamped to the supported range`() {
        assertEquals(
            AppSettings.MIN_PLAYBACK_SPEED,
            AppSettings.Default.copy(playbackSpeed = 0.1f).sanitized().playbackSpeed
        )
        assertEquals(
            AppSettings.MAX_PLAYBACK_SPEED,
            AppSettings.Default.copy(playbackSpeed = 9f).sanitized().playbackSpeed
        )
    }

    @Test
    fun `blank ASR model id falls back to the default`() {
        assertEquals(
            AppSettings.DEFAULT_ASR_MODEL_ID,
            AppSettings.Default.copy(asrModelId = "  ").sanitized().asrModelId
        )
    }

    @Test
    fun `font size inside the range is preserved`() {
        assertEquals(
            34,
            AppSettings.Default
                .copy(zekrFontSizeSp = 34)
                .sanitized()
                .zekrFontSizeSp
        )
    }
}
