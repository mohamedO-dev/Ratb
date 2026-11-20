package com.sabbeh.core.arabic

/**
 * One normalized word used for alignment.
 *
 * [index] is the index in the normalized token list. [sourceIndex] points to
 * the whitespace-separated source word, which lets the UI mark the original
 * displayed word even when NFKC expands a ligature into multiple tokens.
 */
data class ArabicToken(
    val index: Int,
    val sourceIndex: Int,
    val display: String,
    val normalized: String
)

/**
 * Tokenizes Arabic text into normalized words while preserving a stable link to
 * the source word.
 */
object ArabicTokenizer {
    private val WHITESPACE = Regex("\\s+")
    private const val SINGLE_SPACE = " "

    fun tokenize(
        text: String,
        options: ArabicNormalizationOptions = ArabicNormalizationOptions.Default
    ): List<ArabicToken> {
        val tokens = mutableListOf<ArabicToken>()
        val sourceWords = text.trim()
            .split(WHITESPACE)
            .filter(String::isNotEmpty)

        sourceWords.forEachIndexed { sourceIndex, source ->
            val normalizedWords = ArabicNormalizer.normalizeForMatching(source, options)
                .split(SINGLE_SPACE)
                .filter(String::isNotEmpty)

            normalizedWords.forEach { normalized ->
                tokens += ArabicToken(
                    index = tokens.size,
                    sourceIndex = sourceIndex,
                    display = if (normalizedWords.size == 1) source else normalized,
                    normalized = normalized
                )
            }
        }

        return tokens
    }
}
