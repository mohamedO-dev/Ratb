package com.ratb.app.ui.tasbih

import com.ratb.core.arabic.ArabicTextMatcher
import com.ratb.core.arabic.ArabicToken
import com.ratb.core.arabic.ArabicTokenizer
import com.ratb.core.arabic.MatchResult
import com.ratb.core.arabic.MatcherConfig
import kotlin.math.abs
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
 *
 * When one phrase starts with another ("سبحان الله" / "سبحان الله وبحمده")
 * the longer phrase owns every window it matches, and the shorter phrase does
 * not count that window. Live partials can still contain only the opening words
 * of the longer phrase, so [match] can hold a repetition that ends the transcript
 * until a final decode confirms which phrase was recited.
 *
 * A phrase only passes when it was actually spoken as a contiguous run of words.
 * Scattered words inside a different dhikr must not count: "الحمد لله" in the
 * middle of "لا إله إلا الله وحده لا شريك له له الملك وله الحمد" is not a
 * repetition of the short hamdalah.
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

    /** Longer phrases whose opening words are exactly this phrase's words. */
    private val extensions: Map<Int, List<PhraseCandidate>> = candidates.associate { candidate ->
        candidate.index to candidates.filter { other ->
            other.tokenCount > candidate.tokenCount &&
                other.tokens.subList(0, candidate.tokenCount) == candidate.tokens
        }
    }

    /**
     * Returns null only when there is no transcript to score. With
     * [holdIncompletePrefix], a repetition of a phrase that is the opening of a
     * longer phrase is not counted while it still ends the transcript.
     */
    fun match(transcript: String, holdIncompletePrefix: Boolean = false): TasbihPhraseMatch? {
        val transcriptTokens = if (transcript.isBlank() || candidates.isEmpty()) {
            emptyList()
        } else {
            ArabicTokenizer.tokenize(transcript)
        }
        if (transcriptTokens.isEmpty()) return null

        val resolved = candidates
            .map { candidate -> score(candidate, transcript, transcriptTokens) }
            .maxWithOrNull(CANDIDATE_ORDER)
            ?.let { best ->
                if (holdIncompletePrefix) holdIncomplete(best, transcriptTokens.size) else best
            }
        return resolved?.let {
            TasbihPhraseMatch(
                phraseIndex = it.candidate.index,
                score = it.score,
                passed = it.passed,
                count = it.count
            )
        }
    }

    /**
     * Drops the last repetition when it ends the transcript but the phrase might
     * still grow into a longer one. Earlier repetitions are safe: something was
     * already spoken after them.
     */
    private fun holdIncomplete(match: CandidateMatch, transcriptSize: Int): CandidateMatch {
        val hold = match.passed &&
            !extensions[match.candidate.index].isNullOrEmpty() &&
            match.lastEnd == transcriptSize
        return if (hold) match.copy(occurrences = match.occurrences.dropLast(1)) else match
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
                occurrences = occurrences,
                fallback = matcher.match(candidate.text, transcript)
            )
        }

        // Keep the old whole-transcript score for unrelated speech so the UI can
        // show a meaningful "not detected" percentage. It is never accepted on
        // its own; a spoken phrase still needs a contiguous window.
        return CandidateMatch(
            candidate = candidate,
            occurrences = emptyList(),
            fallback = matcher.match(candidate.text, transcript)
        )
    }

    private fun occurrences(
        candidate: PhraseCandidate,
        transcriptTokens: List<ArabicToken>
    ): List<Occurrence> {
        if (candidate.tokenCount == 0) return emptyList()
        val extenders = extensions[candidate.index].orEmpty()
        val results = mutableListOf<Occurrence>()
        var index = 0
        while (index < transcriptTokens.size) {
            val matched = matchAt(candidate, transcriptTokens, index)
            if (matched == null) {
                index += 1
                continue
            }
            // A longer phrase starting here owns the window: the shorter phrase
            // is only its opening words, not a repetition of its own.
            val longerEnd = extenders.firstNotNullOfOrNull { extender ->
                extendsPhrase(extender, candidate, transcriptTokens, index)
            }
            if (longerEnd != null) {
                index = longerEnd
            } else {
                results += Occurrence(matched.result, matched.end)
                index = matched.end
            }
        }
        return results
    }

    /**
     * Returns the end of the words the longer phrase owns after [candidate]'s
     * window, or null when the transcript merely repeats the shorter phrase.
     * Only the words after the window are inspected, so a tolerated match can
     * never swallow the start of the next repetition.
     *
     * A completed suffix owns its whole run. A suffix that has only started
     * (the next word matches its first word) still owns the rest of the
     * transcript: the short phrase is the opening of the longer dhikr, so it is
     * not counted while the recitation is still in progress.
     */
    private fun extendsPhrase(
        extender: PhraseCandidate,
        candidate: PhraseCandidate,
        transcriptTokens: List<ArabicToken>,
        start: Int
    ): Int? {
        val suffix = extender.tokens.drop(candidate.tokenCount)
        val suffixStart = start + candidate.tokenCount
        return if (suffix.isEmpty()) {
            null
        } else {
            completedSuffixEnd(suffix, suffixStart, transcriptTokens)
                ?: startedSuffixEnd(suffix, suffixStart, transcriptTokens)
        }
    }

    /** End of a fully spoken suffix, allowing one extra spoken word. */
    private fun completedSuffixEnd(
        suffix: List<String>,
        suffixStart: Int,
        transcriptTokens: List<ArabicToken>
    ): Int? {
        val expected = suffix.joinToString(SPACE)
        // A recognizer may split the attached conjunction ("و بحمده"), so the
        // spoken suffix can be one word longer than the written one.
        return (0..1)
            .map { extra -> suffixStart + suffix.size + extra }
            .filter { suffixEnd -> suffixEnd <= transcriptTokens.size }
            .firstOrNull { suffixEnd ->
                val spoken = transcriptTokens
                    .subList(suffixStart, suffixEnd)
                    .joinToString(separator = SPACE) { it.normalized }
                matcher.match(expected, spoken).passed
            }
    }

    /** Transcript end while the words after the window still start the suffix. */
    private fun startedSuffixEnd(
        suffix: List<String>,
        suffixStart: Int,
        transcriptTokens: List<ArabicToken>
    ): Int? {
        val next = transcriptTokens.getOrNull(suffixStart) ?: return null
        return if (matcher.match(suffix.first(), next.normalized).passed) {
            transcriptTokens.size
        } else {
            null
        }
    }

    /**
     * Scores every acceptable window length and keeps the best one, so a window
     * with an extra spoken word beats a short window that drops it. Within equal
     * scores the window closest to the phrase length wins.
     */
    private fun matchAt(
        candidate: PhraseCandidate,
        transcriptTokens: List<ArabicToken>,
        start: Int,
        minDelta: Int = -1
    ): WindowMatch? {
        val remaining = transcriptTokens.size - start
        return WINDOW_DELTAS
            .filter { delta -> delta >= minDelta }
            .mapNotNull { delta ->
                val windowSize = candidate.tokenCount + delta
                if (windowSize < 1 || windowSize > remaining) {
                    null
                } else {
                    windowMatch(candidate, transcriptTokens, start, windowSize, delta)
                }
            }
            .maxWithOrNull(WINDOW_ORDER)
    }

    private fun windowMatch(
        candidate: PhraseCandidate,
        transcriptTokens: List<ArabicToken>,
        start: Int,
        windowSize: Int,
        delta: Int
    ): WindowMatch? {
        val window = transcriptTokens
            .subList(start, start + windowSize)
            .joinToString(separator = SPACE) { it.normalized }
        val result = matcher.match(candidate.normalizedText, window)
        val accepted = result.passed ||
            (delta != 0 && result.score >= TASBIH_TOLERANT_THRESHOLD)
        return if (accepted) WindowMatch(result, start + windowSize, delta) else null
    }

    private data class WindowMatch(val result: MatchResult, val end: Int, val delta: Int)

    private data class Occurrence(val result: MatchResult, val end: Int)

    private data class PhraseCandidate(
        val index: Int,
        val text: String,
        val normalizedText: String,
        val tokens: List<String>,
        val tokenCount: Int
    ) {
        companion object {
            fun from(index: Int, text: String): PhraseCandidate {
                val tokens = ArabicTokenizer.tokenize(text).map { it.normalized }
                return PhraseCandidate(
                    index = index,
                    text = text,
                    normalizedText = tokens.joinToString(SPACE),
                    tokens = tokens,
                    tokenCount = tokens.size
                )
            }
        }
    }

    private data class CandidateMatch(
        val candidate: PhraseCandidate,
        val occurrences: List<Occurrence>,
        val fallback: MatchResult
    ) {
        val count: Int get() = occurrences.size

        val score: Int get() = if (occurrences.isEmpty()) {
            fallback.score
        } else {
            occurrences.map { it.result.score }.average().roundToInt()
        }

        val matchedCount: Int get() = if (occurrences.isEmpty()) {
            fallback.matchedCount
        } else {
            occurrences.sumOf { it.result.matchedCount }
        }

        /**
         * Only a contiguous occurrence counts. The whole-transcript alignment
         * is kept for the score shown in the UI, but it cannot pass a phrase
         * whose words merely appear scattered inside a longer dhikr.
         */
        val passed: Boolean get() = occurrences.isNotEmpty()

        val lastEnd: Int? get() = occurrences.lastOrNull()?.end
    }

    private companion object {
        val CANDIDATE_ORDER: Comparator<CandidateMatch> = compareBy<CandidateMatch> {
            it.passed
        }
            .thenBy { it.count }
            .thenBy { it.score }
            .thenBy { it.matchedCount }
            .thenBy { it.candidate.tokenCount }
            .thenByDescending { it.candidate.index }

        val WINDOW_ORDER: Comparator<WindowMatch> = compareBy<WindowMatch> {
            it.result.score
        }.thenByDescending { abs(it.delta) }
    }
}

private const val TASBIH_PASS_THRESHOLD = 70

/** Score floor for a window whose word count is one off from the phrase. */
private const val TASBIH_TOLERANT_THRESHOLD = 60

/** Exact length, one word fewer, then one word more. */
private val WINDOW_DELTAS = intArrayOf(0, -1, 1)
private const val SPACE = " "
