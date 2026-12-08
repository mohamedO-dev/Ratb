package com.ratb.data.content

import com.ratb.core.arabic.ArabicNormalizer
import com.ratb.data.importer.ContentParser
import com.ratb.domain.importer.ImportResult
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
        assertEquals(322, preview.azkar.size)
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

    @Test
    fun `morning and evening follow the reference arrangement`() {
        val file = File("src/main/assets/content/hisn_al_muslim.json")
        val result = ContentParser().parse(
            fileName = file.name,
            content = file.readText(),
            fallbackTitle = "fallback"
        )

        val preview = (result as ImportResult.Success).preview
        val morning = preview.azkar.filter { it.sourceKey?.startsWith("ch027-") == true }
        val evening = preview.azkar.filter { it.sourceKey?.startsWith("ch028-") == true }

        assertEquals(
            listOf("ch027-002", "ch027-003a", "ch027-003b", "ch027-003c"),
            morning.take(4).map { it.sourceKey }
        )
        assertEquals(
            listOf("ch027-001", "ch027-020", "ch027-022", "ch027-023"),
            morning.takeLast(4).map { it.sourceKey }
        )
        assertTrue(
            morning.map { it.sourceKey }.containsAll(
                listOf(
                    "ch027-025",
                    "ch027-026",
                    "ch027-027",
                    "ch027-028",
                    "ch027-029",
                    "ch027-030"
                )
            )
        )

        val eveningKeys = evening.map { it.sourceKey }
        assertEquals(
            listOf("ch028-002", "ch028-003a", "ch028-003b", "ch028-003c"),
            evening.take(4).map { it.sourceKey }
        )
        // The last two verses of Al-Baqarah follow the three Quls.
        assertEquals("ch028-031", eveningKeys.getOrNull(4))
        assertEquals(
            listOf("ch028-001", "ch028-020"),
            evening.takeLast(2).map { it.sourceKey }
        )
        assertTrue(
            evening.map { it.sourceKey }.containsAll(
                listOf(
                    "ch028-023",
                    "ch028-024",
                    "ch028-025",
                    "ch028-026",
                    "ch028-027",
                    "ch028-028"
                )
            )
        )
    }
}
