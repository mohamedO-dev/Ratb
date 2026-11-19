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
}
