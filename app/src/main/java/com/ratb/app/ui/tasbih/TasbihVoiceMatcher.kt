package com.ratb.app.ui.tasbih

import com.ratb.core.arabic.ArabicTextMatcher
import com.ratb.core.arabic.ArabicToken
import com.ratb.core.arabic.ArabicTokenizer
import com.ratb.core.arabic.MatchResult
import com.ratb.core.arabic.MatcherConfig
import com.ratb.core.arabic.WordStatus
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
    val count: Int,
    /** True when the last counted repetition reaches the end of the transcript. */
    val endsTranscript: Boolean = false,
    /** True when a longer phrase starts with this phrase. */
    val canExtend: Boolean = false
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
@Suppress("TooManyFunctions") // Matching, counting, and window helpers in one cohesive matcher.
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
     * Minimum window delta for phrases that extend a shorter dhikr. When the
     * extension only adds a word or two, a window that loses a word is the
     * shorter phrase itself ("سبحان الله" would also match "سبحان الله
     * وبحمده"), so those phrases must keep their full word count. A longer
     * extension may still drop a word because its window stays clearly longer
     * than the opening phrase.
     */
    private val minWindowDeltas: Map<Int, Int> = candidates.mapNotNull { candidate ->
        val longestPrefix = candidates
            .filter { other ->
                other.tokenCount < candidate.tokenCount &&
                    candidate.tokens.subList(0, other.tokenCount) == other.tokens
            }
            .maxOfOrNull { it.tokenCount }
            ?: return@mapNotNull null
        val shortExtension = candidate.tokenCount - longestPrefix <= SHORT_EXTENSION_WORDS
        candidate.index to if (shortExtension) 0 else -1
    }.toMap()

    /**
     * Returns null only when there is no transcript to score. With
     * [holdIncompletePrefix], a repetition of a phrase that is the opening of a
     * longer phrase is not counted while it still ends the transcript.
     */
    fun match(transcript: String, holdIncompletePrefix: Boolean = false): TasbihPhraseMatch? {
        val transcriptTokens = tokenize(transcript)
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
                count = it.count,
                endsTranscript = it.lastEnd == transcriptTokens.size,
                canExtend = extensions[it.candidate.index].orEmpty().isNotEmpty()
            )
        }
    }

    /**
     * Every phrase with at least one counted repetition, most recently spoken
     * first. Continuous voice counting uses this instead of [match] so a new
     * dhikr is picked up from the live partial while the previous one is still
     * in the same utterance, and each phrase keeps its own repetition count.
     *
     * A repetition that lies inside a longer phrase owns no count, so a short
     * dhikr mentioned within a longer one is not counted on its own. With
     * [holdIncompletePrefix] a trailing repetition that might still grow into a
     * longer phrase is left out until a later word confirms it.
     */
    fun matchAll(
        transcript: String,
        holdIncompletePrefix: Boolean = false
    ): List<TasbihPhraseMatch> {
        val transcriptTokens = tokenize(transcript)
        if (transcriptTokens.isEmpty()) return emptyList()

        val scored = candidates.map { candidate ->
            val resolved = score(candidate, transcript, transcriptTokens)
            if (holdIncompletePrefix) {
                holdIncomplete(resolved, transcriptTokens.size)
            } else {
                resolved
            }
        }
        val occurrences = scored.flatMap { match ->
            match.occurrences.map { occurrence ->
                ResolvedOccurrence(
                    phraseIndex = match.candidate.index,
                    tokenCount = match.candidate.tokenCount,
                    candidateCount = match.occurrences.size,
                    occurrence = occurrence
                )
            }
        }
        // Overlapping windows are decided once: an exact window always beats a
        // tolerant one, and a longer phrase owns its shorter neighbour. This is
        // what keeps "سبحان الله" twice from also counting as "سبحان الله
        // وبحمده", while a fully spoken longer dhikr still wins.
        val accepted = mutableListOf<ResolvedOccurrence>()
        occurrences.sortedWith(OCCURRENCE_ORDER).forEach { candidate ->
            if (accepted.none { it.overlaps(candidate) }) accepted += candidate
        }
        return accepted
            .groupBy { it.phraseIndex }
            .values
            .map { group ->
                val ordered = group.sortedBy { it.occurrence.start }
                ResolvedMatch(
                    match = TasbihPhraseMatch(
                        phraseIndex = ordered.first().phraseIndex,
                        score = ordered.map { it.occurrence.result.score }.average().roundToInt(),
                        passed = true,
                        count = ordered.size,
                        endsTranscript = ordered.last().occurrence.end == transcriptTokens.size,
                        canExtend = extensions[ordered.first().phraseIndex].orEmpty().isNotEmpty()
                    ),
                    lastEnd = ordered.last().occurrence.end
                )
            }
            .sortedByDescending { it.lastEnd }
            .map(ResolvedMatch::match)
    }

    /**
     * Returns the index of the longer phrase that starts with [phraseIndex] and
     * whose remaining words open [transcript], or null. This stitches a dhikr
     * that was split by a pause: after a final counted "سبحان الله", the next
     * utterance can be just "وبحمده", which does not match the longer phrase on
     * its own.
     */
    fun continuationOf(phraseIndex: Int, transcript: String): Int? {
        val base = candidates.firstOrNull { it.index == phraseIndex }
        val tokens = tokenize(transcript)
        return if (base == null || tokens.isEmpty()) {
            null
        } else {
            val variants = listOf(tokens, joinConjunction(tokens))
            extensions[phraseIndex].orEmpty().firstNotNullOfOrNull { extender ->
                val suffix = extender.tokens.drop(base.tokenCount)
                variants.firstNotNullOfOrNull { variant ->
                    extender.index.takeIf { completedSuffixEnd(suffix, 0, variant) != null }
                }
            }
        }
    }

    /**
     * The recognizer sometimes splits the attached conjunction ("و بحمده"), so
     * both sides are also tried with that conjunction joined to the next word.
     */
    private fun joinConjunction(tokens: List<ArabicToken>): List<ArabicToken> {
        val words = tokens.map { it.normalized }
        val joined = joinConjunctionWords(words)
        return if (joined == words) tokens else tokenize(joined.joinToString(SPACE))
    }

    private fun joinConjunctionWords(words: List<String>): List<String> =
        if (words.size > 1 && words.first() == CONJUNCTION) {
            listOf(CONJUNCTION + words[1]) + words.drop(2)
        } else {
            words
        }

    /** [transcript] with a leading split conjunction re-attached for matching. */
    fun joinConjunctions(transcript: String): String =
        joinConjunction(tokenize(transcript)).joinToString(SPACE) { it.normalized }

    private fun tokenize(transcript: String): List<ArabicToken> =
        if (transcript.isBlank() || candidates.isEmpty()) {
            emptyList()
        } else {
            ArabicTokenizer.tokenize(transcript)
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
        val minDelta = minWindowDeltas[candidate.index] ?: -1
        var index = 0
        while (index < transcriptTokens.size) {
            val matched = matchAt(candidate, transcriptTokens, index, minDelta)
            if (matched == null) {
                index += 1
                continue
            }
            // A tolerant window may swallow a word that belongs to a neighbour
            // ("الله الحمد لله" for "الحمد لله"), so the occurrence only spans
            // the words that were actually aligned with the phrase.
            val alignment = matched.result.alignment
            val leading = alignment.takeWhile { it.status == WordStatus.EXTRA }.size
            val trailing = alignment.takeLastWhile { it.status == WordStatus.EXTRA }.size
            val start = index + leading
            val end = matched.end - trailing
            if (start < end) {
                // A longer phrase starting here owns the window: the shorter
                // phrase is only its opening words, not a repetition of its own.
                val longerEnd = extenders.firstNotNullOfOrNull { extender ->
                    extendsPhrase(extender, candidate, transcriptTokens, start)
                }
                if (longerEnd != null) {
                    index = longerEnd
                } else {
                    results += Occurrence(
                        result = matched.result,
                        start = start,
                        end = end,
                        delta = end - start - candidate.tokenCount
                    )
                    index = end
                }
            } else {
                index += 1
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
    ): Int? = suffixVariants(suffix)
        .asSequence()
        .flatMap { words ->
            (0..1).asSequence().map { extra -> words to (suffixStart + words.size + extra) }
        }
        .filter { (_, suffixEnd) -> suffixEnd <= transcriptTokens.size }
        .firstOrNull { (words, suffixEnd) ->
            val spoken = transcriptTokens
                .subList(suffixStart, suffixEnd)
                .joinToString(separator = SPACE) { it.normalized }
            matcher.match(words.joinToString(SPACE), spoken).passed
        }
        ?.second

    /** Transcript end while the words after the window still start the suffix. */
    private fun startedSuffixEnd(
        suffix: List<String>,
        suffixStart: Int,
        transcriptTokens: List<ArabicToken>
    ): Int? {
        val next = transcriptTokens.getOrNull(suffixStart) ?: return null
        val firstWords = suffixVariants(suffix).map { it.first() }.distinct()
        return if (firstWords.any { matcher.match(it, next.normalized).passed }) {
            transcriptTokens.size
        } else {
            null
        }
    }

    /** Original suffix words and, when needed, the joined-conjunction variant. */
    private fun suffixVariants(suffix: List<String>): List<List<String>> {
        val joined = joinConjunctionWords(suffix)
        return if (joined == suffix) listOf(suffix) else listOf(suffix, joined)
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

    private data class Occurrence(
        val result: MatchResult,
        val start: Int,
        val end: Int,
        val delta: Int = 0
    )

    private data class ResolvedOccurrence(
        val phraseIndex: Int,
        val tokenCount: Int,
        val candidateCount: Int,
        val occurrence: Occurrence
    ) {
        fun overlaps(other: ResolvedOccurrence): Boolean =
            occurrence.start < other.occurrence.end && other.occurrence.start < occurrence.end
    }

    private data class ResolvedMatch(val match: TasbihPhraseMatch, val lastEnd: Int)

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

        val OCCURRENCE_ORDER: Comparator<ResolvedOccurrence> =
            compareBy<ResolvedOccurrence> { abs(it.occurrence.delta) }
                .thenByDescending { it.tokenCount }
                .thenByDescending { it.occurrence.result.score }
                .thenByDescending { it.candidateCount }
                .thenBy { it.occurrence.start }
    }
}

private const val TASBIH_PASS_THRESHOLD = 70

/** Extensions this short must keep every word; longer ones may drop one. */
private const val SHORT_EXTENSION_WORDS = 2

/** Score floor for a window whose word count is one off from the phrase. */
private const val TASBIH_TOLERANT_THRESHOLD = 60

/** Exact length, one word fewer, then one word more. */
private val WINDOW_DELTAS = intArrayOf(0, -1, 1)
private const val SPACE = " "
private const val CONJUNCTION = "و"
