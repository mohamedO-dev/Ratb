package com.sabbeh.core.arabic

import org.junit.Assert.assertEquals
import org.junit.Test

class WordSimilarityTest {
    @Test
    fun identicalWordsAreFullySimilar() {
        assertEquals(1.0, WordSimilarity.between("الله", "الله"), 0.0)
        assertEquals(1.0, WordSimilarity.between("", ""), 0.0)
    }

    @Test
    fun emptyAndNonEmptyWordsHaveNoSimilarity() {
        assertEquals(0.0, WordSimilarity.between("", "الله"), 0.0)
        assertEquals(0.0, WordSimilarity.between("الله", ""), 0.0)
    }

    @Test
    fun similarityIsSymmetricAndUsesNormalizedLevenshteinDistance() {
        assertEquals(0.75, WordSimilarity.between("الله", "الل"), 0.0)
        assertEquals(
            WordSimilarity.between("الله", "الل"),
            WordSimilarity.between("الل", "الله"),
            0.0
        )
        assertEquals(0.8, WordSimilarity.between("الله", "اللهم"), 0.0)
        assertEquals(0.75, WordSimilarity.between("كتب", "كتاب"), 0.0)
    }
}
