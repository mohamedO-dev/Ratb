package com.ratb.app.ui.azkar

import com.ratb.core.model.Zekr
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AzkarVoiceTrackerTest {
    private val now = Instant.parse("2026-11-25T10:00:00Z")

    private fun zekr(id: String, text: String, repeatCount: Int = 1, order: Int = 0) = Zekr(
        id = id,
        bookId = "book",
        orderIndex = order,
        arabicText = text,
        repeatCount = repeatCount,
        createdAt = now,
        updatedAt = now
    )

    @Test
    fun `a full recitation counts one repetition and completes the zekr`() {
        val tracker = AzkarVoiceTracker(
            listOf(zekr("z1", "سبحان الله وبحمده", repeatCount = 1))
        )

        assertEquals("z1", tracker.target()?.zekrId)
        val submission = checkNotNull(tracker.submit("سبحان الله وبحمده"))

        assertTrue(submission.passed)
        assertEquals("z1", submission.zekrId)
        assertTrue(submission.completedRepetition)
        assertTrue(submission.completedZekr)
        assertEquals(1, tracker.counts()["z1"])
        assertNull(tracker.target())
    }

    @Test
    fun `pauses accumulate coverage instead of discarding it`() {
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr("z1", "سبحان الله وبحمده سبحان الله العظيم", repeatCount = 3)
            )
        )

        val first = checkNotNull(tracker.submit("سبحان الله"))
        assertFalse(first.passed)
        assertEquals(0, tracker.counts().getValue("z1"))
        assertNotNull(tracker.target())

        val second = checkNotNull(tracker.submit("وبحمده سبحان الله العظيم"))
        assertTrue(second.passed)
        assertTrue(second.completedRepetition)
        assertFalse(second.completedZekr)
        assertEquals(1, tracker.counts().getValue("z1"))
        assertEquals(0, tracker.target()?.coverage)
        assertEquals(3, tracker.target()?.repetitionsTarget)
    }

    @Test
    fun `repetitions keep the same target until the count is reached`() {
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr("z1", "سبحان الله وبحمده", repeatCount = 2),
                zekr("z2", "الحمد لله", order = 1)
            )
        )

        assertTrue(checkNotNull(tracker.submit("سبحان الله وبحمده")).completedRepetition)
        assertEquals("z1", tracker.target()?.zekrId)
        assertEquals(1, tracker.target()?.repetitionsDone)

        val done = checkNotNull(tracker.submit("سبحان الله وبحمده"))
        assertTrue(done.completedZekr)
        assertEquals("z2", done.target?.zekrId)
    }

    @Test
    fun `a long zekr completes across several utterances`() {
        val text = "الله لا إله إلا هو الحي القيوم لا تأخذه سنة ولا نوم " +
            "له ما في السماوات وما في الأرض"
        val tracker = AzkarVoiceTracker(listOf(zekr("z1", text)))

        assertFalse(
            checkNotNull(
                tracker.submit("الله لا إله إلا هو الحي القيوم")
            ).passed
        )
        assertFalse(
            checkNotNull(
                tracker.submit("لا تأخذه سنة ولا نوم")
            ).passed
        )
        val done = checkNotNull(tracker.submit("له ما في السماوات وما في الأرض"))

        assertTrue(done.passed)
        assertTrue(done.completedZekr)
        assertEquals(1, tracker.counts().getValue("z1"))
    }

    @Test
    fun `a wrong recitation does not advance the count`() {
        val tracker = AzkarVoiceTracker(
            listOf(zekr("z1", "سبحان الله وبحمده", repeatCount = 1))
        )

        val submission = checkNotNull(tracker.submit("اللهم صل على محمد"))
        assertFalse(submission.passed)
        assertFalse(submission.completedRepetition)
        assertEquals(0, tracker.counts().getValue("z1"))
        assertEquals("z1", tracker.target()?.zekrId)
    }

    @Test
    fun `reciting a later zekr first detects and counts it`() {
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr("z1", "سبحان الله وبحمده", order = 0),
                zekr("z2", "الحمد لله رب العالمين", order = 1)
            )
        )

        assertEquals("z1", tracker.target()?.zekrId)
        val submission = checkNotNull(tracker.submit("الحمد لله رب العالمين"))

        assertTrue(submission.passed)
        assertTrue(submission.completedZekr)
        assertEquals(1, tracker.counts().getValue("z2"))
        assertEquals(0, tracker.counts().getValue("z1"))
    }

    @Test
    fun `switching between azkar keeps partial progress per zekr`() {
        val first = "الله لا إله إلا هو الحي القيوم لا تأخذه سنة ولا نوم"
        val second = "قل هو الله أحد الله الصمد لم يلد ولم يولد"
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr("z1", first, order = 0),
                zekr("z2", second, order = 1)
            )
        )

        assertFalse(checkNotNull(tracker.submit("الله لا إله إلا هو")).passed)
        assertEquals("z1", tracker.target()?.zekrId)

        assertFalse(checkNotNull(tracker.submit("قل هو الله أحد")).passed)
        assertEquals("z2", tracker.target()?.zekrId)

        val done = checkNotNull(tracker.submit("الله الصمد لم يلد ولم يولد"))
        assertTrue(done.passed)
        assertTrue(done.completedZekr)
        assertEquals(1, tracker.counts().getValue("z2"))
        assertEquals(0, tracker.counts().getValue("z1"))
    }

    @Test
    fun `a one-word-off recitation counts at the tolerant threshold`() {
        val tracker = AzkarVoiceTracker(
            listOf(zekr("z1", "سبحان الله وبحمده"))
        )

        val submission = checkNotNull(tracker.submit("سبحان الرحمن وبحمده"))

        assertTrue(submission.score in 60 until 70)
        assertTrue(submission.passed)
        assertTrue(submission.completedZekr)
        assertEquals(1, tracker.counts().getValue("z1"))
    }

    @Test
    fun `a half-recited long zekr still needs the normal threshold`() {
        val tracker = AzkarVoiceTracker(
            listOf(zekr("z1", "الله لا إله إلا هو الحي القيوم"))
        )

        val submission = checkNotNull(tracker.submit("الله لا إله"))

        assertFalse(submission.passed)
        assertEquals(0, tracker.counts().getValue("z1"))
    }

    @Test
    fun `a partial decode counts the target before the final transcript`() {
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr("z1", "سبحان الله وبحمده", order = 0),
                zekr("z2", "الحمد لله", order = 1)
            )
        )

        val live = checkNotNull(tracker.submitPartial("سبحان الله وبحمده"))

        assertTrue(live.passed)
        assertTrue(live.completedZekr)
        assertEquals(1, tracker.counts().getValue("z1"))
        assertEquals("z2", tracker.target()?.zekrId)
    }

    @Test
    fun `an incomplete partial decode leaves the count untouched`() {
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr("z1", "سبحان الله وبحمده سبحان الله العظيم", repeatCount = 2)
            )
        )

        assertNull(tracker.submitPartial("سبحان الله"))

        assertEquals(0, tracker.counts().getValue("z1"))
        assertEquals("z1", tracker.target()?.zekrId)
        assertEquals(0, tracker.target()?.coverage)
    }

    @Test
    fun `partial decode exposes the highlighted words`() {
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr("z1", "سبحان الله وبحمده سبحان الله العظيم", repeatCount = 2)
            )
        )

        assertNull(tracker.submitPartial("سبحان الله"))

        assertEquals(setOf(0, 1), checkNotNull(tracker.target()).highlightedWordIndices)
    }

    @Test
    fun `a partial recitation that stops before the last word does not count`() {
        val tracker = AzkarVoiceTracker(
            listOf(zekr("z1", "سبحان الله وبحمده", repeatCount = 1))
        )

        assertNull(tracker.submitPartial("سبحان الله"))

        assertEquals(0, tracker.counts().getValue("z1"))
        assertEquals("z1", tracker.target()?.zekrId)
        assertEquals(setOf(0, 1), checkNotNull(tracker.target()).highlightedWordIndices)
    }

    @Test
    fun `a partial recitation past the pass threshold waits for the last word`() {
        val tracker = AzkarVoiceTracker(
            listOf(zekr("z1", "الله لا إله إلا هو الحي القيوم", repeatCount = 1))
        )

        assertNull(tracker.submitPartial("الله لا إله إلا هو"))

        assertEquals(0, tracker.counts().getValue("z1"))
        assertEquals("z1", tracker.target()?.zekrId)
        assertEquals(
            setOf(0, 1, 2, 3, 4),
            checkNotNull(tracker.target()).highlightedWordIndices
        )
    }

    @Test
    fun `recognized words are highlighted at their own positions`() {
        val tracker = AzkarVoiceTracker(
            listOf(zekr("z1", "قل هو الله أحد", repeatCount = 2))
        )

        assertNull(tracker.submitPartial("هو الله"))

        assertEquals(setOf(1, 2), checkNotNull(tracker.target()).highlightedWordIndices)
    }

    @Test
    fun `a sliding partial window keeps highlighting past the opening words`() {
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr(
                    "z1",
                    "الحمد لله رب العالمين الرحمن الرحيم مالك يوم الدين إياك نعبد",
                    repeatCount = 2
                )
            )
        )

        assertNull(tracker.submitPartial("الحمد لله رب العالمين الرحمن الرحيم"))
        assertNull(tracker.submitPartial("الرحمن الرحيم مالك يوم الدين إياك"))

        assertEquals(
            (0..9).toSet(),
            checkNotNull(tracker.target()).highlightedWordIndices
        )
    }

    @Test
    fun `a sliding partial window counts once the whole zekr is highlighted`() {
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr(
                    "z1",
                    "الحمد لله رب العالمين الرحمن الرحيم مالك يوم الدين إياك نعبد",
                    repeatCount = 2
                )
            )
        )

        assertNull(tracker.submitPartial("الحمد لله رب العالمين الرحمن الرحيم"))
        assertNull(tracker.submitPartial("الرحمن الرحيم مالك يوم الدين إياك"))
        val live = checkNotNull(tracker.submitPartial("مالك يوم الدين إياك نعبد"))

        assertTrue(live.passed)
        assertTrue(live.completedRepetition)
        assertEquals(1, tracker.counts().getValue("z1"))
    }

    @Test
    fun `highlight keeps earlier words when a partial decode is revised`() {
        val tracker = AzkarVoiceTracker(
            listOf(zekr("z1", "سبحان الله وبحمده", repeatCount = 2))
        )

        assertNull(tracker.submitPartial("سبحان الله"))
        assertNull(tracker.submitPartial("سبحان"))

        assertEquals(setOf(0, 1), checkNotNull(tracker.target()).highlightedWordIndices)
    }

    @Test
    fun `a live core recitation waits for the final when the text ends with an instruction`() {
        val tracker = AzkarVoiceTracker(
            listOf(zekr("z1", "سبحان الله وبحمده (ثلاثا)", repeatCount = 1))
        )

        assertNull(tracker.submitPartial("سبحان الله وبحمده"))
        assertEquals(0, tracker.counts().getValue("z1"))

        val done = checkNotNull(tracker.submit("سبحان الله وبحمده"))

        assertTrue(done.passed)
        assertTrue(done.completedZekr)
        assertEquals(1, tracker.counts().getValue("z1"))
    }

    @Test
    fun `a dropped middle word still counts once the last word is recited`() {
        val tracker = AzkarVoiceTracker(
            listOf(zekr("z1", "سبحان الله وبحمده", repeatCount = 1))
        )

        val submission = checkNotNull(tracker.submit("سبحان وبحمده"))

        assertTrue(submission.passed)
        assertTrue(submission.completedZekr)
        assertEquals(1, tracker.counts().getValue("z1"))
    }

    @Test
    fun `a counted repetition clears the word highlight`() {
        val tracker = AzkarVoiceTracker(
            listOf(zekr("z1", "سبحان الله وبحمده", repeatCount = 2))
        )

        val live = checkNotNull(tracker.submitPartial("سبحان الله وبحمده"))

        assertTrue(live.completedRepetition)
        assertEquals("z1", tracker.target()?.zekrId)
        assertEquals(
            emptySet<Int>(),
            checkNotNull(tracker.target()).highlightedWordIndices
        )
    }

    @Test
    fun `a final incomplete recitation highlights the detected zekr`() {
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr("z1", "سبحان الله وبحمده", order = 0),
                zekr("z2", "الحمد لله رب العالمين", order = 1)
            )
        )

        val submission = checkNotNull(tracker.submit("الحمد لله"))

        assertFalse(submission.passed)
        assertEquals("z2", tracker.target()?.zekrId)
        assertEquals(
            setOf(0, 1),
            checkNotNull(tracker.target()).highlightedWordIndices
        )
    }

    @Test
    fun `a live decode moves to a zekr from the middle of the list`() {
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr("z1", "سبحان الله وبحمده", order = 0),
                zekr("z2", "الحمد لله رب العالمين", order = 1),
                zekr(
                    "z3",
                    "أمسينا وأمسى الملك لله والحمد لله لا إله إلا الله وحده لا شريك له",
                    order = 2
                )
            )
        )

        assertNull(tracker.submitPartial("أمسينا وأمسى الملك لله والحمد لله"))

        assertEquals("z3", tracker.target()?.zekrId)
        assertEquals(
            (0..5).toSet(),
            checkNotNull(tracker.target()).highlightedWordIndices
        )
        assertEquals(0, tracker.counts().getValue("z3"))
        assertEquals(0, tracker.counts().getValue("z1"))
    }

    @Test
    fun `a middle zekr counts from the live decode without touching the first zekr`() {
        val text = "أمسينا وأمسى الملك لله والحمد لله لا إله إلا الله وحده لا شريك له"
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr("z1", "سبحان الله وبحمده", order = 0),
                zekr("z2", "الحمد لله رب العالمين", order = 1),
                zekr("z3", text, order = 2)
            )
        )

        assertNull(tracker.submitPartial("أمسينا وأمسى الملك لله"))
        val live = checkNotNull(tracker.submitPartial(text))

        assertTrue(live.passed)
        assertTrue(live.completedZekr)
        assertEquals("z3", live.zekrId)
        assertEquals(1, tracker.counts().getValue("z3"))
        assertEquals(0, tracker.counts().getValue("z1"))
    }

    @Test
    fun `a noisy live decode keeps the zekr already being recited`() {
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr("z1", "سبحان الله وبحمده", order = 0),
                zekr(
                    "z2",
                    "أمسينا وأمسى الملك لله والحمد لله لا إله إلا الله وحده لا شريك له",
                    order = 1
                )
            )
        )

        assertNull(tracker.submitPartial("أمسينا وأمسى الملك لله"))
        assertEquals("z2", tracker.target()?.zekrId)

        assertNull(tracker.submitPartial("أمسينا وأمسى"))
        assertEquals("z2", tracker.target()?.zekrId)
    }

    @Test
    fun `a partial decode completes a zekr whose first half came in an earlier utterance`() {
        val tracker = AzkarVoiceTracker(
            listOf(zekr("z1", "سبحان الله وبحمده سبحان الله العظيم"))
        )

        assertFalse(checkNotNull(tracker.submit("سبحان الله وبحمده")).passed)
        val live = checkNotNull(
            tracker.submitPartial("سبحان الله وبحمده سبحان الله العظيم")
        )

        assertTrue(live.completedZekr)
        assertEquals(1, tracker.counts().getValue("z1"))
    }

    @Test
    fun `manual counting skips completed azkar`() {
        val tracker = AzkarVoiceTracker(
            listOf(
                zekr("z1", "سبحان الله وبحمده", repeatCount = 2),
                zekr("z2", "الحمد لله", order = 1)
            )
        )

        assertTrue(tracker.increment("z1"))
        assertEquals("z1", tracker.target()?.zekrId)
        assertTrue(tracker.increment("z1"))
        assertEquals("z2", tracker.target()?.zekrId)
        assertTrue(tracker.increment("z2"))
        assertFalse(tracker.increment("z2"))
        assertNull(tracker.target())
    }

    @Test
    fun `manual reset returns the zekr to the target`() {
        val tracker = AzkarVoiceTracker(
            listOf(zekr("z1", "سبحان الله وبحمده", repeatCount = 2)),
            initialCounts = mapOf("z1" to 2)
        )
        assertNull(tracker.target())

        assertTrue(tracker.reset("z1"))
        assertEquals(0, tracker.counts().getValue("z1"))
        assertEquals("z1", tracker.target()?.zekrId)
        assertFalse(tracker.reset("missing"))
    }
}
