package com.sabbeh.core.arabic

import com.sabbeh.core.model.HideLevel
import kotlin.random.Random

/**
 * Deterministic word concealment used by the reader and recite screens.
 *
 * The same seed and level always produce the same mask, so a concealed zekr does
 * not reshuffle when the screen recomposes. The seed is normally the zekr id.
 */
object ArabicConcealment {
    const val MASK = "••••"
    private const val HINT_SUFFIX = " …"
    private const val SEED_MULTIPLIER = 31
    private const val PERCENT_25 = 25
    private const val PERCENT_50 = 50
    private const val PERCENT_75 = 75
    private const val PERCENT_MAX = 100
    private val WHITESPACE = Regex("\\s+")

    /** Conceals [text] as a single display string. */
    fun conceal(text: String, level: HideLevel, seed: String): String {
        val words = splitWords(text)
        return when {
            words.isEmpty() -> text
            level == HideLevel.FIRST_WORD_HINT -> words.first() + HINT_SUFFIX
            else -> concealWords(words, level, seed).joinToString(separator = " ")
        }
    }

    /**
     * Conceals a word list one-to-one. Use this when the UI must keep feedback
     * or accessibility metadata aligned with each displayed word.
     */
    fun concealWords(words: List<String>, level: HideLevel, seed: String): List<String> {
        if (words.isEmpty()) return words
        return when (level) {
            HideLevel.SHOW_ALL -> words
            HideLevel.HIDE_ALL -> List(words.size) { MASK }
            HideLevel.FIRST_WORD_HINT -> words.mapIndexed { index, word ->
                if (index == 0) word else MASK
            }
            HideLevel.RANDOM_25 -> concealRandom(words, PERCENT_25, seed, level)
            HideLevel.RANDOM_50 -> concealRandom(words, PERCENT_50, seed, level)
            HideLevel.RANDOM_75 -> concealRandom(words, PERCENT_75, seed, level)
        }
    }

    fun splitWords(text: String): List<String> =
        text.trim().split(WHITESPACE).filter(String::isNotBlank)

    private fun concealRandom(
        words: List<String>,
        percent: Int,
        seed: String,
        level: HideLevel
    ): List<String> {
        val random = Random(seed.hashCode() + level.ordinal * SEED_MULTIPLIER)
        return words.map { word ->
            if (random.nextInt(PERCENT_MAX) < percent) MASK else word
        }
    }
}
