package com.sabbeh.data.importer

import com.sabbeh.domain.importer.ImportError
import com.sabbeh.domain.importer.ImportFormat
import com.sabbeh.domain.importer.ImportResult
import com.sabbeh.domain.importer.ImportWarning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentParserTest {
    private val parser = ContentParser()

    @Test
    fun parsesJsonChaptersAndBuildsSourceNote() {
        val result = parser.parse(
            fileName = "sample.json",
            content = """
                {
                  "book": {
                    "title": "كتاب تجريبي",
                    "author": "مؤلف",
                    "sourceName": "Source",
                    "license": "MIT",
                    "reviewStatus": "unreviewed",
                    "contentVersion": 3
                  },
                  "chapters": [
                    {
                      "title": "باب أول",
                      "azkar": [
                        {
                          "arabicText": "سُبْحَانَ اللَّهِ",
                          "sourceRef": "مرجع",
                          "repeatCount": 3
                        }
                      ]
                    }
                  ]
                }
            """.trimIndent(),
            fallbackTitle = "Fallback"
        )

        val preview = (result as ImportResult.Success).preview
        assertEquals(ImportFormat.JSON, preview.format)
        assertEquals("كتاب تجريبي", preview.bookTitle)
        assertEquals(3, preview.contentVersion)
        assertEquals("باب أول", preview.azkar.single().category)
        assertEquals(3, preview.azkar.single().repeatCount)
        assertTrue(preview.sourceNote.orEmpty().contains("License: MIT"))
    }

    @Test
    fun parsesTxtTitleAndBlankLineSeparatedAzkar() {
        val result = parser.parse(
            fileName = "my_azkar.txt",
            content = "# أذكاري\n\nسُبْحَانَ اللَّهِ\n\nالْحَمْدُ لِلَّهِ",
            fallbackTitle = "Fallback"
        )

        val preview = (result as ImportResult.Success).preview
        assertEquals("أذكاري", preview.bookTitle)
        assertEquals(
            listOf("سُبْحَانَ اللَّهِ", "الْحَمْدُ لِلَّهِ"),
            preview.azkar.map {
                it.arabicText
            }
        )
        assertEquals(ImportFormat.TXT, preview.format)
    }

    @Test
    fun parsesCsvWithQuotedCommaAndNewline() {
        val result = parser.parse(
            fileName = "azkar.csv",
            content = "arabic_text,translation,source_ref,repeat_count,category\n" +
                "\"سُبْحَانَ اللَّهِ، وَبِحَمْدِهِ\",\"Glory be to Allah\",\"ref\",2,\"تسبيح\"\n" +
                "\"اللَّهُ أَكْبَرُ\nاللَّهُ أَكْبَرُ\",\"Allah is greatest\",\"ref2\",1,\"تكبير\"\n",
            fallbackTitle = "Fallback"
        )

        val preview = (result as ImportResult.Success).preview
        assertEquals(ImportFormat.CSV, preview.format)
        assertEquals(2, preview.azkar.size)
        assertEquals("سُبْحَانَ اللَّهِ، وَبِحَمْدِهِ", preview.azkar[0].arabicText)
        assertEquals(2, preview.azkar[0].repeatCount)
        assertTrue(preview.azkar[1].arabicText.contains("\n"))
    }

    @Test
    fun rejectsMissingArabicText() {
        val result = parser.parse(
            fileName = "azkar.csv",
            content = "arabic_text,translation\n\"Hello\",\"مرحبا\"\n",
            fallbackTitle = "Fallback"
        )

        val failure = result as ImportResult.Failure
        assertEquals(ImportError.EMPTY_ARABIC_TEXT, failure.issues.single().error)
    }

    @Test
    fun rejectsInvalidRepeatCount() {
        val result = parser.parse(
            fileName = "azkar.json",
            content = """
                {
                  "book": {"title": "كتاب"},
                  "azkar": [
                    {"arabicText": "سُبْحَانَ اللَّهِ", "repeatCount": 0}
                  ]
                }
            """.trimIndent(),
            fallbackTitle = "Fallback"
        )

        val failure = result as ImportResult.Failure
        assertEquals(ImportError.INVALID_REPEAT_COUNT, failure.issues.single().error)
    }

    @Test
    fun rejectsNonNumericCsvRepeatCount() {
        val result = parser.parse(
            fileName = "azkar.csv",
            content = "arabic_text,repeat_count\n\"سُبْحَانَ اللَّهِ\",many\n",
            fallbackTitle = "Fallback"
        )

        val failure = result as ImportResult.Failure
        assertEquals(ImportError.INVALID_REPEAT_COUNT, failure.issues.single().error)
    }

    @Test
    fun warnsAboutMissingSourceReferences() {
        val result = parser.parse(
            fileName = "azkar.json",
            content = """
                {
                  "book": {"title": "كتاب"},
                  "azkar": [{"arabicText": "سُبْحَانَ اللَّهِ"}]
                }
            """.trimIndent(),
            fallbackTitle = "Fallback"
        )

        val preview = (result as ImportResult.Success).preview
        assertTrue(ImportWarning.MISSING_SOURCE_REFERENCE in preview.warnings)
    }

    @Test
    fun rejectsUnsupportedFiles() {
        val result = parser.parse(
            fileName = "azkar.pdf",
            content = "not really a pdf",
            fallbackTitle = "Fallback"
        )

        val failure = result as ImportResult.Failure
        assertEquals(ImportError.UNSUPPORTED_FORMAT, failure.issues.single().error)
    }
}
