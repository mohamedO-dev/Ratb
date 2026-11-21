package com.sabbeh.core.arabic

/**
 * One displayed word with its alignment outcome.
 *
 * [sourceIndex] is the index in the whitespace-separated source text, so a UI
 * can keep the original word order even when NFKC expands a ligature into
 * several matching tokens.
 */
data class FeedbackWord(
    val text: String,
    val sourceIndex: Int,
    val status: WordStatus,
    val similarity: Double
)

/**
 * Maps a [MatchResult] to display-ready per-word feedback.
 *
 * Expected words can be [WordStatus.MATCHED], [WordStatus.NEAR_MATCH], or
 * [WordStatus.MISSED]. Transcript words can be [WordStatus.MATCHED],
 * [WordStatus.NEAR_MATCH], or [WordStatus.EXTRA]. When a source word expands to
 * several tokens, the worst token status wins so the UI never hides a problem.
 */
object RecitationFeedback {
    fun expectedWords(match: MatchResult): List<FeedbackWord> = match.alignment
        .mapNotNull { row -> row.expected?.let { token -> token to row } }
        .groupBy { (token, _) -> token.sourceIndex }
        .toSortedMap()
        .map { (sourceIndex, entries) -> feedbackWord(sourceIndex, entries) }

    fun transcriptWords(match: MatchResult): List<FeedbackWord> = match.alignment
        .mapNotNull { row -> row.actual?.let { token -> token to row } }
        .groupBy { (token, _) -> token.sourceIndex }
        .toSortedMap()
        .map { (sourceIndex, entries) -> feedbackWord(sourceIndex, entries) }

    /**
     * Display words for the expected text before a recitation result exists.
     * Words that normalize to nothing (standalone punctuation) are omitted.
     */
    fun displayWords(
        text: String,
        options: ArabicNormalizationOptions = ArabicNormalizationOptions.Default
    ): List<String> = ArabicTokenizer.tokenize(text, options)
        .groupBy { token -> token.sourceIndex }
        .toSortedMap()
        .map { (_, tokens) -> tokens.joinToString(separator = " ") { it.display } }

    private fun feedbackWord(
        sourceIndex: Int,
        entries: List<Pair<ArabicToken, AlignedWord>>
    ): FeedbackWord = FeedbackWord(
        text = entries.joinToString(separator = " ") { (token, _) -> token.display },
        sourceIndex = sourceIndex,
        status = worstStatus(entries.map { (_, row) -> row.status }),
        similarity = entries.minOf { (_, row) -> row.similarity }
    )

    private fun worstStatus(statuses: List<WordStatus>): WordStatus = when {
        WordStatus.MISSED in statuses -> WordStatus.MISSED
        WordStatus.EXTRA in statuses -> WordStatus.EXTRA
        WordStatus.NEAR_MATCH in statuses -> WordStatus.NEAR_MATCH
        else -> WordStatus.MATCHED
    }
}
