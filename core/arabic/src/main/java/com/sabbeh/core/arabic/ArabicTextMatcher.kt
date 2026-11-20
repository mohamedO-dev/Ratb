package com.sabbeh.core.arabic

import kotlin.math.roundToInt

private const val PERCENT = 100.0
private const val MIN_SCORE = 0
private const val MAX_SCORE = 100
private const val COST_SCALE = 1000
private const val NO_SIMILARITY = 0.0
private const val FULL_SIMILARITY = 1.0

/**
 * Deterministic, configurable word-level Arabic recitation matcher.
 *
 * Expected and transcript text are normalized and tokenized, then aligned with
 * Needleman-Wunsch using normalized Levenshtein substitution costs. The score
 * follows PLAN.md §6.2 and is independent of Android and wall-clock state.
 */
class ArabicTextMatcher(private val config: MatcherConfig = MatcherConfig.Default) {
    fun match(expectedText: String, transcriptText: String): MatchResult {
        val expectedWords = ArabicTokenizer.tokenize(expectedText, config.normalization)
        val transcriptWords = ArabicTokenizer.tokenize(transcriptText, config.normalization)
        val alignment = align(expectedWords, transcriptWords)
        val counts = AlignmentCounts.from(alignment)
        val score = score(counts, expectedWords.size)
        val passed = expectedWords.isNotEmpty() &&
            transcriptWords.isNotEmpty() &&
            score >= config.passThreshold

        return MatchResult(
            expectedWords = expectedWords,
            transcriptWords = transcriptWords,
            alignment = alignment,
            matchedCount = counts.matched,
            nearMatchCount = counts.nearMatch,
            missedCount = counts.missed,
            extraCount = counts.extra,
            score = score,
            passed = passed,
            grade = config.gradeFor(score)
        )
    }

    private fun align(
        expectedWords: List<ArabicToken>,
        transcriptWords: List<ArabicToken>
    ): List<AlignedWord> {
        val similarities = Array(expectedWords.size) { expectedIndex ->
            DoubleArray(transcriptWords.size) { transcriptIndex ->
                WordSimilarity.between(
                    expectedWords[expectedIndex].normalized,
                    transcriptWords[transcriptIndex].normalized
                )
            }
        }
        val costs = buildCostTable(similarities, transcriptWords.size)
        return traceback(costs, similarities, expectedWords, transcriptWords)
    }

    private fun buildCostTable(
        similarities: Array<DoubleArray>,
        transcriptCount: Int
    ): Array<IntArray> {
        val rowCount = similarities.size + 1
        val columnCount = transcriptCount + 1
        val costs = Array(rowCount) { IntArray(columnCount) }

        for (row in 1 until rowCount) {
            costs[row][0] = row * COST_SCALE
        }
        for (column in 1 until columnCount) {
            costs[0][column] = column * COST_SCALE
        }
        for (row in 1 until rowCount) {
            for (column in 1 until columnCount) {
                val diagonal = costs[row - 1][column - 1] +
                    substitutionCost(similarities[row - 1][column - 1])
                val deletion = costs[row - 1][column] + COST_SCALE
                val insertion = costs[row][column - 1] + COST_SCALE
                costs[row][column] = minOf(diagonal, deletion, insertion)
            }
        }

        return costs
    }

    private fun traceback(
        costs: Array<IntArray>,
        similarities: Array<DoubleArray>,
        expectedWords: List<ArabicToken>,
        transcriptWords: List<ArabicToken>
    ): List<AlignedWord> {
        var expectedIndex = expectedWords.size
        var transcriptIndex = transcriptWords.size
        val steps = ArrayDeque<AlignmentStep>()

        while (expectedIndex > 0 || transcriptIndex > 0) {
            val diagonal = if (expectedIndex > 0 && transcriptIndex > 0) {
                costs[expectedIndex - 1][transcriptIndex - 1] +
                    substitutionCost(similarities[expectedIndex - 1][transcriptIndex - 1])
            } else {
                null
            }

            when {
                diagonal != null && costs[expectedIndex][transcriptIndex] == diagonal -> {
                    steps.addFirst(
                        AlignmentStep.Pair(
                            expected = expectedWords[expectedIndex - 1],
                            actual = transcriptWords[transcriptIndex - 1],
                            similarity = similarities[expectedIndex - 1][transcriptIndex - 1]
                        )
                    )
                    expectedIndex--
                    transcriptIndex--
                }
                expectedIndex > 0 &&
                    costs[expectedIndex][transcriptIndex] ==
                    costs[expectedIndex - 1][transcriptIndex] + COST_SCALE -> {
                    steps.addFirst(AlignmentStep.Delete(expectedWords[expectedIndex - 1]))
                    expectedIndex--
                }
                else -> {
                    steps.addFirst(AlignmentStep.Insert(transcriptWords[transcriptIndex - 1]))
                    transcriptIndex--
                }
            }
        }

        return flatten(steps)
    }

    private fun flatten(steps: ArrayDeque<AlignmentStep>): List<AlignedWord> {
        val result = mutableListOf<AlignedWord>()
        var alignmentIndex = 0
        steps.forEach { step ->
            when (step) {
                is AlignmentStep.Pair -> appendPair(result, step, alignmentIndex)
                is AlignmentStep.Delete -> result += AlignedWord(
                    expected = step.expected,
                    actual = null,
                    status = WordStatus.MISSED,
                    similarity = NO_SIMILARITY,
                    alignmentIndex = alignmentIndex
                )
                is AlignmentStep.Insert -> result += AlignedWord(
                    expected = null,
                    actual = step.actual,
                    status = WordStatus.EXTRA,
                    similarity = NO_SIMILARITY,
                    alignmentIndex = alignmentIndex
                )
            }
            alignmentIndex++
        }
        return result
    }

    private fun appendPair(
        result: MutableList<AlignedWord>,
        step: AlignmentStep.Pair,
        alignmentIndex: Int
    ) {
        val status = statusFor(step.similarity)
        if (status == WordStatus.MISSED) {
            result += AlignedWord(
                expected = step.expected,
                actual = null,
                status = WordStatus.MISSED,
                similarity = step.similarity,
                alignmentIndex = alignmentIndex
            )
            result += AlignedWord(
                expected = null,
                actual = step.actual,
                status = WordStatus.EXTRA,
                similarity = step.similarity,
                alignmentIndex = alignmentIndex
            )
        } else {
            result += AlignedWord(
                expected = step.expected,
                actual = step.actual,
                status = status,
                similarity = step.similarity,
                alignmentIndex = alignmentIndex
            )
        }
    }

    private fun statusFor(similarity: Double): WordStatus = when {
        similarity >= config.matchThreshold -> WordStatus.MATCHED
        similarity >= config.nearMatchThreshold -> WordStatus.NEAR_MATCH
        else -> WordStatus.MISSED
    }

    private fun score(counts: AlignmentCounts, expectedCount: Int): Int {
        if (expectedCount == MIN_SCORE) return MIN_SCORE

        val weightedMatches = counts.matched + counts.nearMatch * config.nearMatchCredit
        val penalty = minOf(
            counts.extra * config.extraWordPenalty,
            config.maxExtraWordPenalty
        )
        val raw = PERCENT * weightedMatches / expectedCount - penalty
        return raw.roundToInt().coerceIn(MIN_SCORE, MAX_SCORE)
    }
}

internal object WordSimilarity {
    fun between(expected: String, actual: String): Double = when {
        expected == actual -> FULL_SIMILARITY
        expected.isEmpty() || actual.isEmpty() -> NO_SIMILARITY
        else -> {
            val maxLength = maxOf(expected.length, actual.length)
            FULL_SIMILARITY - levenshteinDistance(expected, actual).toDouble() / maxLength
        }
    }

    private fun levenshteinDistance(expected: String, actual: String): Int {
        var previous = IntArray(actual.length + 1) { index -> index }
        var current = IntArray(actual.length + 1)

        for (expectedIndex in expected.indices) {
            current[0] = expectedIndex + 1
            for (actualIndex in actual.indices) {
                val substitution = previous[actualIndex] +
                    if (expected[expectedIndex] == actual[actualIndex]) 0 else 1
                current[actualIndex + 1] = minOf(
                    current[actualIndex] + 1,
                    previous[actualIndex + 1] + 1,
                    substitution
                )
            }
            val swap = previous
            previous = current
            current = swap
        }

        return previous[actual.length]
    }
}

private fun substitutionCost(similarity: Double): Int =
    ((FULL_SIMILARITY - similarity) * COST_SCALE)
        .roundToInt()
        .coerceIn(MIN_SCORE, COST_SCALE)

private sealed interface AlignmentStep {
    data class Pair(val expected: ArabicToken, val actual: ArabicToken, val similarity: Double) :
        AlignmentStep

    data class Delete(val expected: ArabicToken) : AlignmentStep

    data class Insert(val actual: ArabicToken) : AlignmentStep
}

private data class AlignmentCounts(
    val matched: Int,
    val nearMatch: Int,
    val missed: Int,
    val extra: Int
) {
    companion object {
        fun from(alignment: List<AlignedWord>): AlignmentCounts = AlignmentCounts(
            matched = alignment.count { word -> word.status == WordStatus.MATCHED },
            nearMatch = alignment.count { word -> word.status == WordStatus.NEAR_MATCH },
            missed = alignment.count { word -> word.status == WordStatus.MISSED },
            extra = alignment.count { word -> word.status == WordStatus.EXTRA }
        )
    }
}
