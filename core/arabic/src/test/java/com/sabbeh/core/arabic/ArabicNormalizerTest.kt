package com.sabbeh.core.arabic

import org.junit.Assert.assertEquals
import org.junit.Test

class ArabicNormalizerTest {
    @Test
    fun stripsTashkeelAndTatweel() {
        assertEquals(
            "الحمد لله رب العالمين",
            ArabicNormalizer.normalizeForSearch("الحَمْدُ لِلَّهِ رَبِّ العَالَمِينَ")
        )
        assertEquals(
            "بسم الله",
            ArabicNormalizer.normalizeForSearch("بِسْـــمِ اللَّه")
        )
    }

    @Test
    fun unifiesAlefTaMarbutaAndHamzaForms() {
        assertEquals(
            "الاحزاب مسجده مومن",
            ArabicNormalizer.normalizeForSearch("الأحزاب مسجدة مؤمن")
        )
        assertEquals(
            "مصطفي",
            ArabicNormalizer.normalizeForSearch("مصطفى")
        )
    }

    @Test
    fun normalizesArabicAndPersianDigits() {
        assertEquals(
            "سبحان الله 100 42",
            ArabicNormalizer.normalizeForSearch("سبحان الله ١٠٠ ۴۲")
        )
    }

    @Test
    fun removesPunctuationAndCollapsesWhitespace() {
        assertEquals(
            "لا اله الا الله",
            ArabicNormalizer.normalizeForSearch("  لا، إله -- إلا   الله! ")
        )
    }

    @Test
    fun keepsLatinLettersAndDigitsLowercase() {
        assertEquals(
            "sabbeh 2026",
            ArabicNormalizer.normalizeForSearch("Sabbeh, 2026")
        )
    }

    @Test
    fun emptyAndMarkOnlyInputsBecomeEmpty() {
        assertEquals("", ArabicNormalizer.normalizeForSearch(""))
        assertEquals("", ArabicNormalizer.normalizeForSearch("ًٌَُ"))
    }

    @Test
    fun escapesSqlLikeWildcards() {
        assertEquals("100\\% \\_done\\\\", ArabicNormalizer.escapeLikePattern("100% _done\\"))
        assertEquals("%الحمد%", ArabicNormalizer.toLikePattern("الحمد"))
    }

    @Test
    fun matchingNormalizationMatchesSearchByDefault() {
        val samples = listOf(
            "الحَمْدُ لِلَّهِ رَبِّ العَالَمِينَ",
            "الأحزاب مسجدة مؤمن مصطفى ١٢٣",
            "بِسْـــمِ اللَّه",
            "Sabbeh, 2026"
        )

        samples.forEach { sample ->
            assertEquals(
                ArabicNormalizer.normalizeForSearch(sample),
                ArabicNormalizer.normalizeForMatching(sample)
            )
        }
    }

    @Test
    fun taMarbutaAndStandaloneHamzaOptionsAreIndependent() {
        assertEquals(
            "رحمه شيء",
            ArabicNormalizer.normalizeForMatching("رحمة شيء")
        )
        assertEquals(
            "رحمة شي",
            ArabicNormalizer.normalizeForMatching(
                input = "رحمة شيء",
                options = ArabicNormalizationOptions(
                    unifyTaMarbuta = false,
                    removeStandaloneHamza = true
                )
            )
        )
    }

    @Test
    fun normalizesPersianLettersAndNfkcLigature() {
        assertEquals(
            "كتاب مصطفي صلي الله عليه وسلم",
            ArabicNormalizer.normalizeForSearch("کتاب مصطفی ﷺ")
        )
        assertEquals(
            "بير مسوول 100",
            ArabicNormalizer.normalizeForSearch("بئر مسؤول ۱۰۰")
        )
        assertEquals("\u06FA", ArabicNormalizer.normalizeForSearch("\u06FA"))
    }
}
