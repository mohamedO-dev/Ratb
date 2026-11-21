package com.sabbeh.domain.auto

import com.sabbeh.core.model.Book
import com.sabbeh.core.model.Zekr
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoLibraryTest {
    private val now = Instant.parse("2026-11-21T10:00:00Z")
    private val book = Book(
        id = "book-1",
        title = "حصن المسلم",
        author = "سعيد بن علي",
        sortOrder = 0,
        createdAt = now,
        updatedAt = now
    )
    private val recorded = zekr(
        id = "zekr-1",
        text = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",
        audioUri = "content://audio/1"
    )
    private val unrecorded = zekr(
        id = "zekr-2",
        text = "اللَّهُ أَكْبَرُ",
        audioUri = null
    )
    private val library = AutoLibrary(listOf(book), listOf(recorded, unrecorded))

    @Test
    fun `root lists books as folders`() {
        val children = library.children(AutoLibrary.ROOT_ID)

        assertEquals(1, children.size)
        assertEquals("book:book-1", children.single().id)
        assertTrue(children.single().isBrowsable)
        assertFalse(children.single().isPlayable)
    }

    @Test
    fun `book children mark only recorded azkar playable`() {
        val children = library.children("book:book-1")

        assertEquals(2, children.size)
        assertTrue(children.first { it.id == "zekr:zekr-1" }.isPlayable)
        assertFalse(children.first { it.id == "zekr:zekr-2" }.isPlayable)
    }

    @Test
    fun `search matches normalized text and skips unrecorded azkar`() {
        val results = library.search("سبحان الله وبحمده")

        assertEquals(listOf("zekr:zekr-1"), results.map(AutoNode::id))
        assertEquals("content://audio/1", results.single().audioUri)
        assertTrue(library.search("الله أكبر").isEmpty())
    }

    @Test
    fun `unknown ids resolve to null`() {
        assertNull(library.node("book:missing"))
        assertNull(library.node("zekr:missing"))
        assertNull(library.node("other"))
        assertEquals(AutoLibrary.ROOT_ID, library.node(AutoLibrary.ROOT_ID)?.id)
    }

    private fun zekr(id: String, text: String, audioUri: String?) = Zekr(
        id = id,
        bookId = book.id,
        orderIndex = 0,
        arabicText = text,
        audioUri = audioUri,
        createdAt = now,
        updatedAt = now
    )
}
