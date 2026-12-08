package com.ratb.app.ui.tasbih

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TasbihPhraseSimilarityTest {
    @Test
    fun `equivalent text is identical despite tashkeel and split conjunction`() {
        assertTrue(
            TasbihPhraseSimilarity.isIdentical("سبحان الله و بحمده", "سبحان الله وبحمده")
        )
        assertTrue(TasbihPhraseSimilarity.isIdentical("سُبْحَانَ اللَّهِ", "سبحان الله"))
        assertFalse(TasbihPhraseSimilarity.isIdentical("سبحان الله", "سبحان الله وبحمده"))
    }

    @Test
    fun `a prefix relation is found in both directions`() {
        assertEquals(
            TasbihPhraseRelation.PREFIX,
            TasbihPhraseSimilarity.relation("سبحان الله", "سبحان الله وبحمده")
        )
        assertEquals(
            TasbihPhraseRelation.PREFIX,
            TasbihPhraseSimilarity.relation("سبحان الله وبحمده", "سبحان الله")
        )
    }

    @Test
    fun `a phrase nested inside another is reported`() {
        assertEquals(
            TasbihPhraseRelation.NESTED,
            TasbihPhraseSimilarity.relation(
                "الحمد لله",
                "لا حول ولا قوة إلا بالله الحمد لله"
            )
        )
    }

    @Test
    fun `a one word difference is near`() {
        assertEquals(
            TasbihPhraseRelation.NEAR,
            TasbihPhraseSimilarity.relation("سبحانك الله", "سبحان الله")
        )
    }

    @Test
    fun `unrelated dhikr is not reported`() {
        assertNull(TasbihPhraseSimilarity.relation("الحمد لله", "الله أكبر"))
    }

    @Test
    fun `find reports every existing phrase that can be confused`() {
        val phrases = listOf("سبحان الله", "الحمد لله", "سبحان الله وبحمده")

        val similar = TasbihPhraseSimilarity.find("سبحان الله العظيم", phrases)

        assertEquals(listOf(0, 2), similar.map { it.index })
        assertEquals(
            listOf(TasbihPhraseRelation.PREFIX, TasbihPhraseRelation.NEAR),
            similar.map { it.relation }
        )
    }

    @Test
    fun `blank input has no similarities`() {
        assertTrue(TasbihPhraseSimilarity.find("   ", listOf("سبحان الله")).isEmpty())
    }
}
