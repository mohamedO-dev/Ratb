@file:Suppress("TooManyFunctions")

package com.sabbeh.app.ui.azkar

import com.sabbeh.core.arabic.ArabicTextMatcher
import com.sabbeh.core.arabic.MatchResult
import com.sabbeh.core.arabic.MatcherConfig
import com.sabbeh.core.model.Zekr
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

private fun MatchResult.accepted(): Boolean {
    if (passed) return true
    val wordDelta = abs(expectedWords.size - transcriptWords.size)
    return score >= TOLERANT_THRESHOLD && wordDelta <= TOLERANT_WORD_DELTA
}

/** The azkar card currently waiting for recitation, plus its live coverage. */
data class VoiceTarget(
    val zekrId: String,
    val repetitionsDone: Int,
    val repetitionsTarget: Int,
    val coverage: Int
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
 * Every final transcript is matched against all zekrs in the section. The
 * best-scoring zekr becomes the target, so the user can start from any card
 * instead of following the list order. Heard words are kept per zekr, which
 * lets long azkar complete across several utterances and lets the user switch
 * between azkar without losing partial progress.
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
            coverage = if (zekrId == candidateId) coverage else 0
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

    /**
     * Live partial decode. Only the current target is matched, so the cost stays
     * small enough to run while the user is still speaking; partial progress is
     * never stored, because the final transcript carries the whole utterance.
     * Returns a counted submission as soon as the target passes, and null while
     * it is still incomplete.
     */
    fun submitPartial(transcript: String): VoiceSubmission? {
        val trimmed = transcript.trim()
        val zekrId = target()?.zekrId
        if (trimmed.isEmpty() || zekrId == null) return null
        val match = matcher.match(texts.getValue(zekrId), accumulate(zekrId, trimmed))
        return if (match.accepted()) record(zekrId, match) else null
    }

    /** Returns null when every zekr in the section is already complete. */
    fun submit(transcript: String): VoiceSubmission? {
        val trimmed = transcript.trim()
        val detected = when {
            trimmed.isBlank() -> null
            else -> detect(trimmed) ?: fallback(trimmed)
        }
        return detected?.let {
            heard[it.zekrId] = it.accumulated
            candidateId = it.zekrId
            coverage = it.match.score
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

    /**
     * When nothing matches, keep the old behaviour and accumulate against the
     * current target so a noisy transcript does not move the highlight around.
     */
    private fun fallback(transcript: String): Detection? {
        val zekrId = target()?.zekrId ?: return null
        val text = texts.getValue(zekrId)
        val accumulated = accumulate(zekrId, transcript)
        return Detection(zekrId, accumulated, matcher.match(text, accumulated), text.length)
    }

    private fun accumulate(zekrId: String, transcript: String): String =
        listOf(heard[zekrId], transcript)
            .filterNotNull()
            .filter(String::isNotBlank)
            .joinToString(" ")

    private fun isIncomplete(zekrId: String): Boolean =
        counts.getValue(zekrId) < repetitionTargets.getValue(zekrId)

    private fun forget(zekrId: String) {
        heard.remove(zekrId)
        if (candidateId == zekrId) candidateId = null
        coverage = 0
    }

    private data class Detection(
        val zekrId: String,
        val accumulated: String,
        val match: MatchResult,
        val textLength: Int
    ) {
        /** Highest score wins; longer expected text breaks ties between nested azkar. */
        fun isBetterThan(other: Detection?): Boolean = when {
            other == null -> true
            match.score != other.match.score -> match.score > other.match.score
            textLength != other.textLength -> textLength > other.textLength
            else -> false
        }
    }
}
