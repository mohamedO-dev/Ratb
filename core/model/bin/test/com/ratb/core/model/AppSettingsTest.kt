package com.ratb.core.model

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
    fun `negative microphone ids fall back to the system default`() {
        assertEquals(
            AppSettings.DEFAULT_ASR_MIC_DEVICE_ID,
            AppSettings.Default.copy(asrMicDeviceId = -7).sanitized().asrMicDeviceId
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
    fun `legacy model ids fall back to the default`() {
        listOf(
            "whisper-small-q5_1",
            "whisper-base-q5_1",
            "whisper-tiny-q5_1",
            "vosk-small-ar-0.3",
            "vosk-ar-mgb2-0.4",
            "quran-asr-small-int8"
        ).forEach { legacyId ->
            assertEquals(
                AppSettings.DEFAULT_ASR_MODEL_ID,
                AppSettings.Default.copy(asrModelId = legacyId).sanitized().asrModelId
            )
        }
    }

    @Test
    fun `Vosk is no longer selectable`() {
        assertEquals(
            AsrEngine.NAWAH,
            AppSettings.Default.copy(asrEngine = AsrEngine.VOSK).sanitized().asrEngine
        )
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
            AppSettings.Default
                .copy(zekrFontSizeSp = AppSettings.DEFAULT_FONT_SIZE_SP)
                .uiFontScale,
            0.001f
        )
        assertEquals(
            AppSettings.MAX_UI_FONT_SCALE,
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
