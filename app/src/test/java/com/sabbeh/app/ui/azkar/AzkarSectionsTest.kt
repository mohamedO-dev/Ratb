package com.sabbeh.app.ui.azkar

import com.sabbeh.core.model.Zekr
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AzkarSectionsTest {
    @Test
    fun `groups azkar by category and keeps the written title`() {
        val sections = AzkarSections.group(
            listOf(
                zekr("a", "أذكار النوم"),
                zekr("b", "أذكار الصباح"),
                zekr("c", "أذكار النوم")
            )
        )

        assertEquals(listOf("أذكار الصباح", "أذكار النوم"), sections.map { it.title })
        assertEquals(listOf("a", "c"), sections[1].zekrs.map { it.id }.sorted())
    }

    @Test
    fun `known times come first and uncategorized comes last`() {
        val sections = AzkarSections.group(
            listOf(
                zekr("z", null),
                zekr("x", "أذكار السفر"),
                zekr("y", "أذكار المساء"),
                zekr("w", "أذكار الصباح")
            )
        )

        assertEquals(
            listOf("أذكار الصباح", "أذكار المساء", "أذكار السفر", null),
            sections.map { it.title }
        )
        assertNull(sections.last().title)
    }

    @Test
    fun `hamza and tashkeel variants share a section`() {
        val sections = AzkarSections.group(
            listOf(
                zekr("a", "اذكار الصباح"),
                zekr("b", "أذكار الصَّباح")
            )
        )

        assertEquals(1, sections.size)
        assertEquals(2, sections.single().zekrs.size)
    }

    @Test
    fun `blank categories are treated as uncategorized`() {
        val sections = AzkarSections.group(listOf(zekr("a", "   ")))

        assertEquals(1, sections.size)
        assertNull(sections.single().title)
    }

    private fun zekr(id: String, category: String?): Zekr = Zekr(
        id = id,
        bookId = "book",
        orderIndex = id.first().code,
        arabicText = "ذكر",
        category = category,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH
    )
}
