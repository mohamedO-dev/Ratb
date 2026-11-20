package com.sabbeh.core.arabic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicTokenizerTest {
    @Test
    fun keepsSourceIndexesForDisplayMapping() {
        val tokens = ArabicTokenizer.tokenize("لا، -- إله إلا الله!")

        assertEquals(4, tokens.size)
        assertEquals(listOf(0, 2, 3, 4), tokens.map { token -> token.sourceIndex })
        assertEquals("لا،", tokens[0].display)
        assertEquals("لا", tokens[0].normalized)
        assertTrue(tokens.none { token -> token.normalized.isEmpty() })
    }

    @Test
    fun expandsNfkcLigatureIntoMultipleNormalizedTokens() {
        val tokens = ArabicTokenizer.tokenize("ﷺ")

        assertEquals(4, tokens.size)
        assertEquals(listOf(0, 0, 0, 0), tokens.map { token -> token.sourceIndex })
        assertEquals(
            listOf("صلي", "الله", "عليه", "وسلم"),
            tokens.map { token -> token.normalized }
        )
        assertEquals(
            listOf("صلي", "الله", "عليه", "وسلم"),
            tokens.map { token -> token.display }
        )
    }

    @Test
    fun blankAndMarkOnlyTextProducesNoTokens() {
        assertTrue(ArabicTokenizer.tokenize("").isEmpty())
        assertTrue(ArabicTokenizer.tokenize(" \n\t ").isEmpty())
        assertTrue(ArabicTokenizer.tokenize("ًٌَُ --").isEmpty())
    }

    @Test
    fun appliesNormalizationOptions() {
        val defaultTokens = ArabicTokenizer.tokenize("رحمة شيء")
        assertEquals(listOf("رحمه", "شيء"), defaultTokens.map { token -> token.normalized })

        val strictTokens = ArabicTokenizer.tokenize(
            text = "رحمة شيء",
            options = ArabicNormalizationOptions(
                unifyTaMarbuta = false,
                removeStandaloneHamza = true
            )
        )
        assertEquals(listOf("رحمة", "شي"), strictTokens.map { token -> token.normalized })
    }
}
