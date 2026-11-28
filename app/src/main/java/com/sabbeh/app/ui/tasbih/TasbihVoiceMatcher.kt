package com.sabbeh.app.ui.tasbih

import com.sabbeh.core.arabic.ArabicTextMatcher
import com.sabbeh.core.arabic.ArabicToken
import com.sabbeh.core.arabic.ArabicTokenizer
import com.sabbeh.core.arabic.MatchResult
import com.sabbeh.core.arabic.MatcherConfig
import kotlin.math.roundToInt

/**
 * One phrase candidate for a transcript, even when it did not pass.
 *
 * [count] is the number of non-overlapping repetitions found in this utterance.
 * It is zero when the transcript did not contain the phrase.
 */
internal data class TasbihPhraseMatch(
    val phraseIndex: Int,
    val score: Int,
    val passed: Boolean,
    val count: Int
)

/**
 * Finds which tasbih phrase was recited and how many times it was repeated.
 *
 * Every phrase is scored against sliding windows of the transcript. A window is
 * accepted when it passes the same Arabic matcher used by recite mode, then the
 * scan jumps past it so one spoken phrase cannot be counted twice. The exact
 * phrase length is tried first; when that fails, a window one word shorter or
 * longer is also accepted with a slightly lower score, so recognition that drops
 * or adds a word ("لا إله الله", "الله يا أكبر") still counts. The best candidate
 * wins by passed state, repetition count, score, matched words, and finally
 * phrase length, so "سبحان الله وبحمده" is not swallowed by "سبحان الله" and
 * "سبحان الله سبحان الله سبحان الله" counts three times.
 */
internal class TasbihVoiceMatcher(
    phrases: List<String>,
    private val matcher: ArabicTextMatcher = ArabicTextMatcher(
        MatcherConfig(passThreshold = TASBIH_PASS_THRESHOLD)
    )
) {
    private val candidates = phrases.mapIndexedNotNull { index, text ->
        text.trim()
            .takeIf(String::isNotEmpty)
            ?.let { PhraseCandidate.from(index, it) }
    }

    /** Returns null only when there is no transcript to score. */
    fun match(transcript: String): TasbihPhraseMatch? {
        val transcriptTokens = if (transcript.isBlank() || candidates.isEmpty()) {
            emptyList()
        } else {
            ArabicTokenizer.tokenize(transcript)
        }
        val best = transcriptTokens
            .takeIf { it.isNotEmpty() }
            ?.let { tokens ->
                candidates
                    .map { candidate -> score(candidate, transcript, tokens) }
                    .maxWithOrNull(CANDIDATE_ORDER)
            }

        return best?.let {
            TasbihPhraseMatch(
                phraseIndex = it.candidate.index,
                score = it.score,
                passed = it.passed,
                count = it.count
            )
        }
    }

    private fun score(
        candidate: PhraseCandidate,
        transcript: String,
        transcriptTokens: List<ArabicToken>
    ): CandidateMatch {
        val occurrences = occurrences(candidate, transcriptTokens)
        if (occurrences.isNotEmpty()) {
            return CandidateMatch(
                candidate = candidate,
                score = occurrences.map { it.score }.average().roundToInt(),
                passed = true,
                count = occurrences.size,
                matchedCount = occurrences.sumOf { it.matchedCount }
            )
        }

        // Keep the old whole-transcript score for unrelated speech so the UI can
        // show a meaningful "not detected" percentage. A non-contiguous match
        // (for example a filler word inside the phrase) still counts once.
        val fallback = matcher.match(candidate.text, transcript)
        return CandidateMatch(
            candidate = candidate,
            score = fallback.score,
            passed = fallback.passed,
            count = if (fallback.passed) 1 else 0,
            matchedCount = fallback.matchedCount
        )
    }

    private fun occurrences(
        candidate: PhraseCandidate,
        transcriptTokens: List<ArabicToken>
    ): List<MatchResult> {
        if (candidate.tokenCount == 0) return emptyList()
        val results = mutableListOf<MatchResult>()
        var index = 0
        while (index < transcriptTokens.size) {
            val matched = matchAt(candidate, transcriptTokens, index)
            if (matched != null) {
                results += matched.result
                index = matched.end
            } else {
                index += 1
            }
        }
        return results
    }

    /**
     * Tries the exact phrase length first so a longer window cannot swallow the
     * start of the next repetition, then one word shorter and one word longer.
     * Shorter/longer windows need a lower score because a dropped or added word
     * costs part of the phrase.
     */
    private fun matchAt(
        candidate: PhraseCandidate,
        transcriptTokens: List<ArabicToken>,
        start: Int
    ): WindowMatch? {
        val remaining = transcriptTokens.size - start
        for (delta in WINDOW_DELTAS) {
            val windowSize = candidate.tokenCount + delta
            if (windowSize < 1 || windowSize > remaining) continue
            val window = transcriptTokens
                .subList(start, start + windowSize)
                .joinToString(separator = SPACE) { it.normalized }
            val result = matcher.match(candidate.normalizedText, window)
            val accepted = result.passed ||
                (delta != 0 && result.score >= TASBIH_TOLERANT_THRESHOLD)
            if (accepted) return WindowMatch(result, start + windowSize)
        }
        return null
    }

    private data class WindowMatch(val result: MatchResult, val end: Int)

    private data class PhraseCandidate(
        val index: Int,
        val text: String,
        val normalizedText: String,
        val tokenCount: Int
    ) {
        companion object {
            fun from(index: Int, text: String): PhraseCandidate {
                val tokens = ArabicTokenizer.tokenize(text)
                return PhraseCandidate(
                    index = index,
                    text = text,
                    normalizedText = tokens.joinToString(SPACE) { it.normalized },
                    tokenCount = tokens.size
                )
            }
        }
    }

    private data class CandidateMatch(
        val candidate: PhraseCandidate,
        val score: Int,
        val passed: Boolean,
        val count: Int,
        val matchedCount: Int
    )

    private companion object {
        val CANDIDATE_ORDER: Comparator<CandidateMatch> = compareBy<CandidateMatch> {
            it.passed
        }
            .thenBy { it.count }
            .thenBy { it.score }
            .thenBy { it.matchedCount }
            .thenBy { it.candidate.tokenCount }
            .thenByDescending { it.candidate.index }
    }
}

private const val TASBIH_PASS_THRESHOLD = 70

/** Score floor for a window whose word count is one off from the phrase. */
private const val TASBIH_TOLERANT_THRESHOLD = 60

/** Exact length first, then one word fewer, then one word more. */
private val WINDOW_DELTAS = intArrayOf(0, -1, 1)
private const val SPACE = " "
