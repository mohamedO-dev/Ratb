package com.sabbeh.core.arabic

import com.sabbeh.core.model.RecallGrade

enum class WordStatus {
    MATCHED,
    NEAR_MATCH,
    MISSED,
    EXTRA
}

/**
 * One row of the alignment.
 *
 * A high- or near-similarity pair has both sides set. A low-similarity
 * substitution is emitted as two rows sharing an [alignmentIndex]: a [MISSED]
 * expected word and an [EXTRA] transcript word. A gap has one side set.
 */
data class AlignedWord(
    val expected: ArabicToken?,
    val actual: ArabicToken?,
    val status: WordStatus,
    val similarity: Double,
    val alignmentIndex: Int
)

data class MatchResult(
    val expectedWords: List<ArabicToken>,
    val transcriptWords: List<ArabicToken>,
    val alignment: List<AlignedWord>,
    val matchedCount: Int,
    val nearMatchCount: Int,
    val missedCount: Int,
    val extraCount: Int,
    val score: Int,
    val passed: Boolean,
    val grade: RecallGrade
) {
    val expectedCount: Int
        get() = expectedWords.size

    val transcriptCount: Int
        get() = transcriptWords.size
}
