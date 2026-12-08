package com.ratb.app.ui.tasbih

import com.ratb.core.arabic.ArabicTokenizer
import kotlin.math.abs

/** How a new dhikr relates to one that is already in the picker. */
internal enum class TasbihPhraseRelation {
    IDENTICAL,
    PREFIX,
    NESTED,
    NEAR
}

/** One existing phrase that may be confused with the text being added. */
internal data class SimilarPhrase(
    val index: Int,
    val text: String,
    val relation: TasbihPhraseRelation
)

/**
 * Checks a dhikr against the existing list before it is saved. Two phrases are
 * compared as normalized words, so tashkeel, letter variants, and a split
 * conjunction ("و بحمده") do not hide a duplicate or a prefix relationship.
 */
internal object TasbihPhraseSimilarity {
    private const val CONJUNCTION = "و"
    private const val NEAR_DISTANCE = 1

    fun find(text: String, phrases: List<String>): List<SimilarPhrase> {
        val words = words(text)
        if (words.isEmpty()) return emptyList()
        return phrases.mapIndexedNotNull { index, phrase ->
            val other = words(phrase)
            relation(words, other)?.let { kind -> SimilarPhrase(index, phrase, kind) }
        }
    }

    fun relation(left: String, right: String): TasbihPhraseRelation? =
        relation(words(left), words(right))

    fun isIdentical(left: String, right: String): Boolean = words(left) == words(right)

    private fun relation(left: List<String>, right: List<String>): TasbihPhraseRelation? = when {
        left.isEmpty() || right.isEmpty() -> null
        left == right -> TasbihPhraseRelation.IDENTICAL
        startsWith(left, right) || startsWith(right, left) -> TasbihPhraseRelation.PREFIX
        containsRun(left, right) || containsRun(right, left) -> TasbihPhraseRelation.NESTED
        editDistance(left, right) <= NEAR_DISTANCE -> TasbihPhraseRelation.NEAR
        else -> null
    }

    /** Normalized words with a standalone conjunction joined to the next word. */
    private fun words(text: String): List<String> {
        val source = ArabicTokenizer.tokenize(text).map { it.normalized }
        val result = mutableListOf<String>()
        var index = 0
        while (index < source.size) {
            val word = source[index]
            val next = source.getOrNull(index + 1)
            if (word == CONJUNCTION && next != null) {
                result += CONJUNCTION + next
                index += 2
            } else {
                result += word
                index += 1
            }
        }
        return result
    }

    private fun startsWith(prefix: List<String>, phrase: List<String>): Boolean =
        prefix.size < phrase.size && phrase.take(prefix.size) == prefix

    private fun containsRun(outer: List<String>, inner: List<String>): Boolean =
        inner.size < outer.size &&
            (0..outer.size - inner.size).any { start ->
                outer.subList(start, start + inner.size) == inner
            }

    /** Word-level Levenshtein distance, with an early exit past [NEAR_DISTANCE]. */
    private fun editDistance(left: List<String>, right: List<String>): Int {
        if (abs(left.size - right.size) > NEAR_DISTANCE) return NEAR_DISTANCE + 1
        var previous = IntArray(right.size + 1) { it }
        var current = IntArray(right.size + 1)
        left.forEachIndexed { row, word ->
            current[0] = row + 1
            right.forEachIndexed { column, other ->
                val substitution = previous[column] + if (word == other) 0 else 1
                current[column + 1] = minOf(
                    current[column] + 1,
                    previous[column + 1] + 1,
                    substitution
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[right.size]
    }
}
