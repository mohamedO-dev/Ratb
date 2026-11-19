package com.sabbeh.core.arabic

import java.text.Normalizer
import java.util.Locale

/**
 * Arabic normalization used for search shadow columns and query strings.
 *
 * This is intentionally deterministic and independent of Android. The full
 * recitation matcher in M4 will add token alignment and scoring on top of this
 * pipeline.
 */
object ArabicNormalizer {
    private val WHITESPACE = Regex("\\s+")

    fun normalizeForSearch(input: String): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .mapNotNull(::normalizeChar)
            .joinToString(separator = "")

        return normalized.replace(WHITESPACE, " ").trim()
    }

    fun escapeLikePattern(input: String): String = buildString(input.length) {
        input.forEach { character ->
            when (character) {
                '\\' -> append("\\\\")
                '%' -> append("\\%")
                '_' -> append("\\_")
                else -> append(character)
            }
        }
    }

    fun toLikePattern(normalizedQuery: String): String = "%${escapeLikePattern(normalizedQuery)}%"

    private fun normalizeChar(character: Char): Char? = when {
        character.isWhitespace() -> ' '
        isIgnoredMark(character) -> null
        else -> (normalizedDigit(character) ?: unifyLetter(character))
            .takeIf(Char::isLetterOrDigit)
    }

    private fun isIgnoredMark(character: Char): Boolean =
        character == '\u0640' || IGNORED_RANGES.any { character in it }

    private fun normalizedDigit(character: Char): Char? = when (character) {
        in '\u0660'..'\u0669' -> '0' + (character - '\u0660')
        in '\u06F0'..'\u06F9' -> '0' + (character - '\u06F0')
        else -> null
    }

    private fun unifyLetter(character: Char): Char = when (character) {
        'أ', 'إ', 'آ', 'ٱ' -> 'ا'
        'ى', 'ی' -> 'ي'
        'ة' -> 'ه'
        'ؤ' -> 'و'
        'ئ' -> 'ي'
        'ک' -> 'ك'
        else -> character
    }

    private val IGNORED_RANGES = listOf(
        '\u0610'..'\u061A',
        '\u064B'..'\u065F',
        '\u0670'..'\u0670',
        '\u06D6'..'\u06ED',
        '\u08D3'..'\u08FF'
    )
}
