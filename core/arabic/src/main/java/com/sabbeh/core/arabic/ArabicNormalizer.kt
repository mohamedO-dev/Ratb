package com.sabbeh.core.arabic

import java.text.Normalizer
import java.util.Locale

/**
 * Options for the shared Arabic normalization pipeline.
 *
 * Search always uses [Default]. Recitation matching may opt out of ta-marbuta
 * unification or remove a standalone hamza, depending on the ASR engine's
 * output conventions.
 */
data class ArabicNormalizationOptions(
    val unifyTaMarbuta: Boolean = true,
    val removeStandaloneHamza: Boolean = false
) {
    companion object {
        val Default = ArabicNormalizationOptions()
    }
}

/**
 * Arabic normalization used for search shadow columns and recitation matching.
 *
 * The pipeline is deterministic and independent of Android: NFKC, lowercase,
 * tashkeel/Quranic-mark/tatweel removal, digit folding, letter unification,
 * punctuation removal, and whitespace collapse.
 */
object ArabicNormalizer {
    private const val STANDALONE_HAMZA = 'ء'
    private val WHITESPACE = Regex("\\s+")

    fun normalizeForSearch(input: String): String =
        normalize(input, ArabicNormalizationOptions.Default)

    fun normalizeForMatching(
        input: String,
        options: ArabicNormalizationOptions = ArabicNormalizationOptions.Default
    ): String = normalize(input, options)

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

    private fun normalize(input: String, options: ArabicNormalizationOptions): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .mapNotNull { character -> normalizeChar(character, options) }
            .joinToString(separator = "")

        return normalized.replace(WHITESPACE, " ").trim()
    }

    private fun normalizeChar(character: Char, options: ArabicNormalizationOptions): Char? = when {
        character.isWhitespace() -> ' '
        isIgnoredMark(character) -> null
        character == STANDALONE_HAMZA && options.removeStandaloneHamza -> null
        else -> (normalizedDigit(character) ?: unifyLetter(character, options))
            .takeIf(Char::isLetterOrDigit)
    }

    private fun isIgnoredMark(character: Char): Boolean =
        character == '\u0640' || IGNORED_RANGES.any { character in it }

    private fun normalizedDigit(character: Char): Char? = when (character) {
        in '\u0660'..'\u0669' -> '0' + (character - '\u0660')
        in '\u06F0'..'\u06F9' -> '0' + (character - '\u06F0')
        else -> null
    }

    private fun unifyLetter(character: Char, options: ArabicNormalizationOptions): Char =
        when (character) {
            'أ', 'إ', 'آ', 'ٱ' -> 'ا'
            'ى', 'ی' -> 'ي'
            'ة' -> if (options.unifyTaMarbuta) 'ه' else 'ة'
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
