package com.sabbeh.domain.asr

import com.sabbeh.core.model.AppSettings
import com.sabbeh.core.model.AsrEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrModelCatalogTest {
    @Test
    fun `ids are unique`() {
        assertEquals(
            AsrModelCatalog.models.size,
            AsrModelCatalog.models.map { it.id }.toSet().size
        )
    }

    @Test
    fun `the settings default exists in the catalog`() {
        assertNotNull(AsrModelCatalog.find(AppSettings.DEFAULT_ASR_MODEL_ID))
    }

    @Test
    fun `find returns null for unknown ids`() {
        assertNull(AsrModelCatalog.find("missing"))
    }

    @Test
    fun `catalog entries use HTTPS, pinned checksums, and a matching format`() {
        AsrModelCatalog.models.forEach { model ->
            assertTrue(model.url, model.url.startsWith("https://"))
            assertEquals(model.id, 64, model.sha256.length)
            assertTrue(model.sha256.all { it in "0123456789abcdef" })
            assertTrue(model.downloadBytes > 0)
            assertTrue(model.installedBytes >= model.downloadBytes)
            when (model.format) {
                AsrModelFormat.VOSK_ZIP -> {
                    assertEquals(AsrEngine.VOSK, model.engine)
                    assertTrue(model.url.endsWith(".zip"))
                    assertTrue(model.installedBytes > model.downloadBytes)
                }
                AsrModelFormat.NAWAH_ONNX_BUNDLE -> {
                    assertEquals(AsrEngine.NAWAH, model.engine)
                    assertEquals(model.downloadBytes, model.files.sumOf { it.bytes })
                    assertTrue(model.files.isNotEmpty())
                    model.files.forEach { file ->
                        assertTrue(file.url.startsWith("https://"))
                        assertEquals(64, file.sha256.length)
                        assertTrue(file.name.isNotBlank())
                    }
                }
            }
        }
    }

    @Test
    fun `default model is Nawah`() {
        assertEquals(AsrModelCatalog.NawahSmall, AsrModelCatalog.default)
        assertEquals(AppSettings.DEFAULT_ASR_MODEL_ID, AsrModelCatalog.default.id)
        assertEquals(AsrEngine.NAWAH, AsrModelCatalog.default.engine)
    }

    @Test
    fun `the catalog contains no whisper models`() {
        assertTrue(AsrModelCatalog.models.none { it.id.startsWith("whisper") })
    }

    @Test
    fun `each engine has a default model`() {
        assertEquals(AsrModelCatalog.SmallArabic, AsrModelCatalog.defaultFor(AsrEngine.VOSK))
        assertEquals(AsrModelCatalog.NawahSmall, AsrModelCatalog.defaultFor(AsrEngine.NAWAH))
        assertNull(AsrModelCatalog.defaultFor(AsrEngine.SYSTEM))
    }
}
