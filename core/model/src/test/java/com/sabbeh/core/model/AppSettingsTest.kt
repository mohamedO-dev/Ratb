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
        assertEquals(AsrEngine.NAWAH, settings.asrEngine)
        assertEquals(1.0f, settings.playbackSpeed)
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
                .copy(zekrFontSizeSp = 200)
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
    fun `legacy whisper model ids fall back to the default`() {
        listOf(
            "whisper-small-q5_1",
            "whisper-base-q5_1",
            "whisper-tiny-q5_1"
        ).forEach { legacyId ->
            assertEquals(
                AppSettings.DEFAULT_ASR_MODEL_ID,
                AppSettings.Default.copy(asrModelId = legacyId).sanitized().asrModelId
            )
        }
    }

    @Test
    fun `ui font scale spans the supported font sizes`() {
        assertEquals(
            AppSettings.MIN_UI_FONT_SCALE,
            AppSettings.Default
                .copy(zekrFontSizeSp = AppSettings.MIN_FONT_SIZE_SP)
                .uiFontScale,
            0.001f
        )
        assertEquals(
            1f,
            AppSettings.Default.copy(zekrFontSizeSp = 50).uiFontScale,
            0.001f
        )
        assertEquals(
            AppSettings.MIN_UI_FONT_SCALE +
                (AppSettings.MAX_FONT_SIZE_SP - AppSettings.MIN_FONT_SIZE_SP) *
                AppSettings.UI_FONT_SCALE_PER_SP,
            AppSettings.Default
                .copy(zekrFontSizeSp = AppSettings.MAX_FONT_SIZE_SP)
                .uiFontScale,
            0.001f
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
