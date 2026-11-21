package com.sabbeh.domain.auto

import com.sabbeh.core.arabic.ArabicNormalizer
import com.sabbeh.core.model.Book
import com.sabbeh.core.model.Zekr

/** A browsable or playable node exposed to Android Auto. */
data class AutoNode(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val isBrowsable: Boolean = false,
    val isPlayable: Boolean = false,
    val audioUri: String? = null
)

/**
 * Pure browse-tree builder for the car media library: books at the root, azkar
 * inside each book. A zekr is playable only when it has an attached recording;
 * there is no speech synthesis, so unrecorded azkar are omitted from search
 * results that Auto can play.
 */
class AutoLibrary(private val books: List<Book>, private val zekrs: List<Zekr>) {
    fun rootNode(): AutoNode = AutoNode(
        id = ROOT_ID,
        title = ROOT_TITLE,
        isBrowsable = true
    )

    fun children(parentId: String): List<AutoNode> = when {
        parentId == ROOT_ID ->
            books
                .sortedWith(compareBy(Book::sortOrder, Book::title))
                .map(::bookNode)
        parentId.startsWith(BOOK_PREFIX) -> {
            val bookId = parentId.removePrefix(BOOK_PREFIX)
            val book = books.firstOrNull { it.id == bookId } ?: return emptyList()
            zekrs
                .filter { it.bookId == bookId }
                .sortedBy(Zekr::orderIndex)
                .map { zekrNode(it, book) }
        }
        else -> emptyList()
    }

    fun node(id: String): AutoNode? = when {
        id == ROOT_ID -> rootNode()
        id.startsWith(BOOK_PREFIX) ->
            books
                .firstOrNull { it.id == id.removePrefix(BOOK_PREFIX) }
                ?.let(::bookNode)
        id.startsWith(ZEKR_PREFIX) -> {
            val zekr = zekrs.firstOrNull { it.id == id.removePrefix(ZEKR_PREFIX) }
            val book = zekr?.let { z -> books.firstOrNull { it.id == z.bookId } }
            if (zekr != null && book != null) zekrNode(zekr, book) else null
        }
        else -> null
    }

    /** Playable zekr nodes whose text or book title matches the query. */
    fun search(query: String, limit: Int = SEARCH_LIMIT): List<AutoNode> {
        val normalized = ArabicNormalizer.normalizeForSearch(query)
        if (normalized.isBlank()) return emptyList()
        return zekrs.asSequence()
            .filter { it.audioUri != null }
            .mapNotNull { zekr ->
                val book = books.firstOrNull { it.id == zekr.bookId } ?: return@mapNotNull null
                val haystack = ArabicNormalizer.normalizeForSearch(
                    "${zekr.arabicText} ${book.title}"
                )
                if (haystack.contains(normalized)) zekrNode(zekr, book) else null
            }
            .take(limit)
            .toList()
    }

    private fun bookNode(book: Book): AutoNode = AutoNode(
        id = "$BOOK_PREFIX${book.id}",
        title = book.title,
        subtitle = book.author,
        isBrowsable = true
    )

    private fun zekrNode(zekr: Zekr, book: Book): AutoNode = AutoNode(
        id = "$ZEKR_PREFIX${zekr.id}",
        title = zekr.arabicText.take(TITLE_LENGTH),
        subtitle = book.title,
        isPlayable = zekr.audioUri != null,
        audioUri = zekr.audioUri
    )

    companion object {
        const val ROOT_ID = "root"
        const val ROOT_TITLE = "Sabbeh"
        const val BOOK_PREFIX = "book:"
        const val ZEKR_PREFIX = "zekr:"
        private const val SEARCH_LIMIT = 50
        private const val TITLE_LENGTH = 80
    }
}
