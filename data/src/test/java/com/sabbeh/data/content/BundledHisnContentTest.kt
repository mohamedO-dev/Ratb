package com.sabbeh.data.content

import com.sabbeh.core.arabic.ArabicNormalizer
import com.sabbeh.data.importer.ContentParser
import com.sabbeh.domain.importer.ImportResult
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledHisnContentTest {
    @Test
    fun `bundled book parses into chapters with counts and references`() {
        val file = File("src/main/assets/content/hisn_al_muslim.json")
        assertTrue("missing bundled asset: ${file.absolutePath}", file.isFile)

        val result = ContentParser().parse(
            fileName = file.name,
            content = file.readText(),
            fallbackTitle = "fallback"
        )

        val preview = (result as ImportResult.Success).preview
        assertEquals("حصن المسلم", preview.bookTitle)
        assertEquals(132, preview.azkar.map { it.category }.distinct().size)
        assertEquals(309, preview.azkar.size)
        assertTrue(preview.azkar.none { it.arabicText.contains("الشَّيْطَانِ الرَّجِيمِ") })
        assertTrue(
            preview.azkar.none { zekr ->
                ArabicNormalizer.normalizeForSearch(zekr.arabicText)
                    .contains(ArabicNormalizer.normalizeForSearch("بسم الله الرحمن الرحيم"))
            }
        )
        assertTrue(preview.azkar.all { !it.category.isNullOrBlank() })
        assertTrue(preview.azkar.all { it.repeatCount in 1..1000 })
        assertTrue(preview.azkar.all { !it.sourceRef.isNullOrBlank() })
        assertTrue(preview.azkar.all { it.arabicText.isNotBlank() })
        assertTrue(preview.warnings.isEmpty())
    }
}
