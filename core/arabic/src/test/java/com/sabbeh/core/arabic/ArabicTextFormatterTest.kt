package com.sabbeh.core.arabic

import org.junit.Assert.assertEquals
import org.junit.Test

class ArabicTextFormatterTest {
    @Test
    fun `removes tashkeel while preserving letters and spaces`() {
        assertEquals(
            "سبحان الله وبحمده",
            ArabicTextFormatter.stripTashkeel("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ")
        )
    }

    @Test
    fun `preserves punctuation and line breaks`() {
        assertEquals(
            "اللهم صل على محمد.\nاللهم بارك",
            ArabicTextFormatter.stripTashkeel(
                "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ.\nاللَّهُمَّ بَارِكْ"
            )
        )
    }

    @Test
    fun `removes tatweel`() {
        assertEquals("الله", ArabicTextFormatter.stripTashkeel("اللـــه"))
    }

    @Test
    fun `text without tashkeel is unchanged`() {
        assertEquals("لا حول ولا قوة", ArabicTextFormatter.stripTashkeel("لا حول ولا قوة"))
    }
}
