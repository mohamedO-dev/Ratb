@file:Suppress("TooManyFunctions")

package com.ratb.app.ui.azkar

import com.ratb.core.arabic.ArabicTextMatcher
import com.ratb.core.arabic.FeedbackWord
import com.ratb.core.arabic.MatchResult
import com.ratb.core.arabic.MatcherConfig
import com.ratb.core.arabic.RecitationFeedback
import com.ratb.core.arabic.WordStatus
import com.ratb.core.model.Zekr
import kotlin.math.abs

/**
 * Voice recitation pass threshold. It is lower than the recite-mode default
 * because azkar voice mode is cumulative: every utterance is appended to the
 * words already heard, so a few recognition slips must not block the count.
 * A phrase that is one word off is accepted down to [TOLERANT_THRESHOLD].
 */
internal val VoiceMatcherConfig: MatcherConfig = MatcherConfig(passThreshold = 70)

/**
 * A phrase that is one word off (dropped or added) still counts at 60, mirroring
 * the tasbih counter's tolerant windows. Longer gaps keep the 70 threshold so a
 * half-recited long zekr is not accepted.
 */
private const val TOLERANT_THRESHOLD = 60
private const val TOLERANT_WORD_DELTA = 1
private val SOURCE_WORD_SEPARATOR = Regex("\\s+")

/**
 * A live window may start in the middle of a zekr, so the zekr it belongs to is
 * chosen by how much of the spoken words it explains, not by how much of its own
 * text was covered. The current target keeps the lead until another zekr
 * explains the speech this much better, and only once that zekr shares at least
 * a couple of words, so a noisy partial does not bounce the card around.
 */
private const val SWITCH_FIT_MARGIN = 20
private const val MIN_SWITCH_MATCHED = 2
private const val PERCENT = 100

private fun MatchResult.accepted(): Boolean {
    if (passed) return true
    val wordDelta = abs(expectedWords.size - transcriptWords.size)
    return score >= TOLERANT_THRESHOLD && wordDelta <= TOLERANT_WORD_DELTA
}

/**
 * A live transcript is normally a prefix of the zekr while the user is still
 * speaking, so a 70% score can be reached before the last words. Requiring the
 * final source word to be recognized keeps a long zekr (and its highlight) from
 * moving to the next card before the recitation ends. Utterance-final decoding
 * keeps the tolerant one-word window, which also covers azkar whose displayed
 * text ends with an instruction or a reference that is not recited.
 */
private fun MatchResult.reachedEnd(): Boolean {
    val last = RecitationFeedback.expectedWords(this).lastOrNull() ?: return false
    return last.status == WordStatus.MATCHED || last.status == WordStatus.NEAR_MATCH
}

/** The azkar card currently waiting for recitation, plus its live coverage. */
data class VoiceTarget(
    val zekrId: String,
    val repetitionsDone: Int,
    val repetitionsTarget: Int,
    val coverage: Int,
    /** Source indices of the words already recognized in this repetition. */
    val highlightedWordIndices: Set<Int> = emptySet()
)

/** Result of one recognized utterance against the current target. */
data class VoiceSubmission(
    val zekrId: String,
    val score: Int,
    val passed: Boolean,
    val completedRepetition: Boolean,
    val completedZekr: Boolean,
    val target: VoiceTarget?
)

/**
 * Counts azkar from continuous speech and detects which zekr is being recited.
 *
 * Every decode, live partials included, is matched against all zekrs in the
 * section. The zekr that explains the spoken words best becomes the target, so
 * the user can start from any card in the list and the card follows the
 * recitation while it is still in progress. Heard words are kept per zekr,
 * which lets long azkar complete across several utterances and lets the user
 * switch between azkar without losing partial progress.
 *
 * Transcripts are held in memory only and never logged or persisted.
 */
internal class AzkarVoiceTracker(
    zekrs: List<Zekr>,
    initialCounts: Map<String, Int> = emptyMap(),
    private val matcher: ArabicTextMatcher = ArabicTextMatcher(VoiceMatcherConfig)
) {
    private val texts = LinkedHashMap<String, String>()
    private val repetitionTargets = LinkedHashMap<String, Int>()
    private val counts = LinkedHashMap<String, Int>()
    private val heard = HashMap<String, String>()
    private var candidateId: String? = null
    private var coverage = 0
    private var highlightedZekrId: String? = null
    private val highlightedIndices = linkedSetOf<Int>()

    init {
        zekrs.forEach { zekr ->
            val target = zekr.repeatCount.coerceAtLeast(1)
            texts[zekr.id] = zekr.arabicText
            repetitionTargets[zekr.id] = target
            counts[zekr.id] = (initialCounts[zekr.id] ?: 0).coerceIn(0, target)
        }
    }

    val zekrIds: List<String> get() = texts.keys.toList()

    fun counts(): Map<String, Int> = counts.toMap()

    fun target(): VoiceTarget? {
        val zekrId = candidateId
            ?.takeIf { isIncomplete(it) }
            ?: texts.keys.firstOrNull(::isIncomplete)
            ?: return null
        return VoiceTarget(
            zekrId = zekrId,
            repetitionsDone = counts.getValue(zekrId),
            repetitionsTarget = repetitionTargets.getValue(zekrId),
            coverage = if (zekrId == candidateId) coverage else 0,
            highlightedWordIndices = if (zekrId == highlightedZekrId) {
                highlightedIndices.toSet()
            } else {
                emptySet()
            }
        )
    }

    /** Manual tap or reset. Returns true when the stored count changed. */
    fun increment(zekrId: String): Boolean {
        val target = repetitionTargets[zekrId]
        val current = counts[zekrId]
        if (target != null && current != null && current < target) {
            counts[zekrId] = current + 1
            forget(zekrId)
            return true
        }
        return false
    }

    fun reset(zekrId: String): Boolean {
        if (!counts.containsKey(zekrId)) return false
        counts[zekrId] = 0
        forget(zekrId)
        return true
    }

    /** Drops the live word highlight, for example when voice mode restarts. */
    fun clearHighlights() {
        highlightedZekrId = null
        highlightedIndices.clear()
    }

    /**
     * Live partial decode. Every zekr still needing repetitions is scored, so
     * starting a zekr from the middle of the list moves the target and its
     * highlight to that zekr while the user is still speaking, instead of
     * waiting for the utterance-final decode. The count only advances once the
     * user has reached the final word. A partial transcript is otherwise a
     * prefix of the zekr, and counting it would move the card while the user is
     * still reciting. Returns that counted submission, and null while it is
     * still incomplete.
     */
    fun submitPartial(transcript: String): VoiceSubmission? {
        val detected = transcript.trim()
            .takeIf(String::isNotEmpty)
            ?.let(::select)
            ?: return null
        val zekrId = detected.zekrId
        candidateId = zekrId
        rememberHighlight(zekrId, detected.match, detected.accumulated)
        return if (reachedZekrEnd(zekrId, detected.match)) {
            record(zekrId, detected.match)
        } else {
            null
        }
    }

    /**
     * A live window covers only the last few seconds of speech, so on a long
     * zekr its score against the whole text stays low even when it holds the
     * final word. The highlight follows every recognized word across windows, so
     * a zekr whose words have all been marked is complete even when this window
     * alone scores below the threshold. Utterance-final decoding still uses the
     * normal threshold, which also covers azkar whose displayed text ends with an
     * instruction or a reference that is not recited.
     */
    private fun reachedZekrEnd(zekrId: String, match: MatchResult): Boolean =
        allWordsHighlighted(zekrId) || (match.accepted() && match.reachedEnd())

    private fun allWordsHighlighted(zekrId: String): Boolean {
        val sourceWordCount = texts.getValue(zekrId)
            .trim()
            .split(SOURCE_WORD_SEPARATOR)
            .size
        return highlightedZekrId == zekrId && highlightedIndices.size >= sourceWordCount
    }

    /** Returns null when every zekr in the section is already complete. */
    fun submit(transcript: String): VoiceSubmission? {
        val trimmed = transcript.trim()
        if (trimmed.isBlank()) return null
        val detected = select(trimmed)
        return detected?.let {
            heard[it.zekrId] = it.accumulated
            candidateId = it.zekrId
            coverage = it.match.score
            rememberHighlight(it.zekrId, it.match, it.accumulated)
            if (it.match.accepted()) {
                record(it.zekrId, it.match)
            } else {
                VoiceSubmission(
                    zekrId = it.zekrId,
                    score = it.match.score,
                    passed = false,
                    completedRepetition = false,
                    completedZekr = false,
                    target = target()
                )
            }
        }
    }

    private fun record(zekrId: String, match: MatchResult): VoiceSubmission {
        forget(zekrId)
        val next = counts.getValue(zekrId) + 1
        counts[zekrId] = next
        return VoiceSubmission(
            zekrId = zekrId,
            score = match.score,
            passed = true,
            completedRepetition = true,
            completedZekr = next >= repetitionTargets.getValue(zekrId),
            target = target()
        )
    }

    /**
     * The zekr this utterance belongs to: the best fit among the zekrs that
     * still need repetitions, with the current target kept unless another one
     * clearly explains the words better.
     */
    private fun select(transcript: String): Detection? {
        val current = target()
            ?.zekrId
            ?.let { detectionFor(it, transcript) }
        val best = detect(transcript)
        return when {
            best == null -> current
            current == null -> best
            best.zekrId == current.zekrId -> best
            best.matched >= MIN_SWITCH_MATCHED &&
                best.fit - current.fit >= SWITCH_FIT_MARGIN -> best
            else -> current
        }
    }

    private fun detectionFor(zekrId: String, transcript: String): Detection {
        val text = texts.getValue(zekrId)
        val accumulated = accumulate(zekrId, transcript)
        return Detection(zekrId, accumulated, matcher.match(text, accumulated), text.length)
    }

    private fun detect(transcript: String): Detection? {
        var best: Detection? = null
        texts.forEach { (zekrId, text) ->
            if (!isIncomplete(zekrId)) return@forEach
            val accumulated = accumulate(zekrId, transcript)
            val match = matcher.match(text, accumulated)
            if (match.matchedCount + match.nearMatchCount == 0) return@forEach
            val candidate = Detection(zekrId, accumulated, match, text.length)
            if (candidate.isBetterThan(best)) best = candidate
        }
        return best
    }

    private fun accumulate(zekrId: String, transcript: String): String =
        listOf(heard[zekrId], transcript)
            .filterNotNull()
            .filter(String::isNotBlank)
            .joinToString(" ")

    private fun isIncomplete(zekrId: String): Boolean =
        counts.getValue(zekrId) < repetitionTargets.getValue(zekrId)

    /**
     * Keeps the recognized word marks of the current repetition monotonic.
     * Partial decodes arrive several times per utterance, and a revised
     * transcript can drop a word it previously recognized, so only adding
     * indices keeps the green words from jumping back and forth.
     */
    private fun rememberHighlight(zekrId: String, match: MatchResult, transcript: String) {
        if (highlightedZekrId != zekrId) {
            highlightedZekrId = zekrId
            highlightedIndices.clear()
        }
        highlightWords(zekrId, match, transcript).forEach { word ->
            if (word.status == WordStatus.MATCHED || word.status == WordStatus.NEAR_MATCH) {
                highlightedIndices += word.sourceIndex
            }
        }
    }

    /**
     * Aligns the utterance with the part of the zekr it covers.
     *
     * The live partial window slides over the last few seconds of speech, so it
     * can start in the middle of the zekr and every partial covers a different
     * span. Scoping the source from the start of the text therefore pinned the
     * alignment to the opening words and the highlight stopped advancing while
     * the recitation went on. The source is instead tried at the offsets near
     * the words already recognized, and the best-fitting window is kept, so the
     * highlight follows the recitation wherever the window now starts.
     */
    private fun highlightWords(
        zekrId: String,
        match: MatchResult,
        transcript: String
    ): List<FeedbackWord> {
        val sourceWords = texts.getValue(zekrId).trim().split(SOURCE_WORD_SEPARATOR)
        val spokenWords = match.transcriptWords.map { token -> token.sourceIndex }.distinct().size
        val best = if (sourceWords.isEmpty() || spokenWords == 0) {
            null
        } else {
            scopedHighlight(sourceWords, spokenWords, transcript)
        }
        return best
            ?.let { scope ->
                RecitationFeedback.expectedWords(scope.match)
                    .map { word -> word.copy(sourceIndex = word.sourceIndex + scope.offset) }
            }
            .orEmpty()
    }

    /**
     * Tries the zekr offsets around the recognized words and keeps the one where
     * the utterance actually fits. One extra word covers a dropped word.
     */
    private fun scopedHighlight(
        sourceWords: List<String>,
        spokenWords: Int,
        transcript: String
    ): ScopedHighlight? {
        val progress = progressIndex()
        val windowWords = spokenWords + 1
        val firstOffset = (progress - spokenWords).coerceAtLeast(0)
        val lastOffset = (progress + spokenWords).coerceAtMost(sourceWords.lastIndex)
        return (firstOffset..lastOffset)
            .map { offset ->
                val source = sourceWords.drop(offset).take(windowWords).joinToString(" ")
                ScopedHighlight(offset, matcher.match(source, transcript))
            }
            .maxWithOrNull(
                compareBy<ScopedHighlight> { it.match.matchedCount + it.match.nearMatchCount }
                    .thenBy { it.match.score }
                    .thenByDescending { abs(it.offset - progress) }
                    .thenBy { it.offset }
            )
    }

    /** A zekr slice starting at [offset] and its alignment with the utterance. */
    private data class ScopedHighlight(val offset: Int, val match: MatchResult)

    /** Number of zekr words already recognized from the start of the repetition. */
    private fun progressIndex(): Int {
        var index = 0
        while (index in highlightedIndices) index += 1
        return index
    }

    private fun forget(zekrId: String) {
        heard.remove(zekrId)
        if (candidateId == zekrId) candidateId = null
        if (highlightedZekrId == zekrId) clearHighlights()
        coverage = 0
    }

    private data class Detection(
        val zekrId: String,
        val accumulated: String,
        val match: MatchResult,
        val textLength: Int
    ) {
        val matched: Int = match.matchedCount + match.nearMatchCount

        /** Share of the spoken words this zekr explains, 0..100. */
        val fit: Int = if (match.transcriptCount == 0) {
            0
        } else {
            PERCENT * matched / match.transcriptCount
        }

        /**
         * The zekr that covers more of what was actually said wins, which keeps
         * a long middle zekr from losing to a short card that only shares its
         * opening word. The score then breaks ties in favour of an exact short
         * zekr over a long one that contains it.
         */
        fun isBetterThan(other: Detection?): Boolean = when {
            other == null -> true
            fit != other.fit -> fit > other.fit
            matched != other.matched -> matched > other.matched
            match.score != other.match.score -> match.score > other.match.score
            textLength != other.textLength -> textLength > other.textLength
            else -> false
        }
    }
}
