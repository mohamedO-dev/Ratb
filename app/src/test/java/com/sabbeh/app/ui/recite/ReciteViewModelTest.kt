package com.sabbeh.app.ui.recite

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import com.sabbeh.core.arabic.WordStatus
import com.sabbeh.core.model.AppSettings
import com.sabbeh.core.model.AsrEngine
import com.sabbeh.core.model.LearningState
import com.sabbeh.core.model.RecallGrade
import com.sabbeh.core.model.ReviewLog
import com.sabbeh.core.model.ReviewMode
import com.sabbeh.core.model.Zekr
import com.sabbeh.data.asr.AsrEngineFactory
import com.sabbeh.domain.asr.AsrError
import com.sabbeh.domain.asr.AsrEvent
import com.sabbeh.domain.asr.AsrSessionConfig
import com.sabbeh.domain.asr.AsrStartResult
import com.sabbeh.domain.asr.SpeechRecognizerEngine
import com.sabbeh.domain.common.Clock
import com.sabbeh.domain.common.IdGenerator
import com.sabbeh.domain.repository.ProgressRepository
import com.sabbeh.domain.repository.ReviewRepository
import com.sabbeh.domain.repository.SettingsRepository
import com.sabbeh.domain.repository.ZekrRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ReciteViewModelTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val reviewed = mutableListOf<ReviewLog>()
    private var now = Instant.parse("2026-11-21T10:00:00Z")

    private lateinit var context: Context
    private lateinit var engine: SpeechRecognizerEngine
    private lateinit var events: MutableSharedFlow<AsrEvent>
    private lateinit var factory: AsrEngineFactory
    private lateinit var settings: MutableStateFlow<AppSettings>
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var zekrRepository: ZekrRepository
    private lateinit var reviewRepository: ReviewRepository
    private lateinit var progressRepository: ProgressRepository

    private val zekr = Zekr(
        id = "zekr-1",
        bookId = "book-1",
        orderIndex = 0,
        arabicText = "الحَمْدُ لِلَّهِ رَبِّ العَالَمِينَ",
        createdAt = now,
        updatedAt = now
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        context = mockk { every { filesDir } returns temp.root }
        events = MutableSharedFlow(extraBufferCapacity = 16)
        engine = mockk()
        every { engine.events } returns events
        coEvery { engine.start(any()) } returns AsrStartResult.Started
        coEvery { engine.stop() } returns Unit
        coEvery { engine.cancel() } returns Unit
        coEvery { engine.close() } returns Unit
        factory = mockk { every { create(any()) } returns engine }
        settings = MutableStateFlow(
            AppSettings(asrEngine = AsrEngine.WHISPER, saveRecordings = false)
        )
        settingsRepository = mockk()
        every { settingsRepository.settings } returns settings
        zekrRepository = mockk { every { observeZekr(zekr.id) } returns flowOf(zekr) }
        progressRepository = mockk { coEvery { getProgress(any()) } returns null }
        reviewRepository = mockk {
            coEvery { recordReview(any(), any(), any()) } answers {
                reviewed += firstArg<ReviewLog>()
            }
            coEvery { recordReview(any()) } answers { reviewed += firstArg<ReviewLog>() }
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a final transcript is matched and saved without the transcript text`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            collectState(viewModel)

            viewModel.start()
            advanceUntilIdle()
            events.emit(AsrEvent.Ready(AsrEngine.WHISPER))
            events.emit(AsrEvent.Partial("الحمد لله رب"))
            events.emit(AsrEvent.Final("الحمد لله رب العالمين"))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(100, state.match?.score)
            assertTrue(checkNotNull(state.match).passed)
            assertEquals(RecallGrade.EASY, state.match?.grade)
            assertEquals(
                listOf("الحَمْدُ", "لِلَّهِ", "رَبِّ", "العَالَمِينَ"),
                state.displayWords
            )
            assertEquals(4, state.expectedWords.size)
            assertEquals(List(4) { WordStatus.MATCHED }, state.expectedWords.map { it.status })
            assertEquals(4, state.transcriptWords.size)
            assertFalse(state.isListening)
            assertFalse(state.isSaving)
            assertTrue(state.saved)
            assertFalse(state.saveFailed)

            val log = reviewed.single()
            assertEquals("review-1", log.id)
            assertEquals(zekr.id, log.zekrId)
            assertEquals(ReviewMode.RECITE, log.mode)
            assertEquals(100, log.score)
            assertEquals(RecallGrade.EASY, log.grade)
            assertNull(log.transcript)
            assertEquals(LearningState.NEW, log.stateBefore)
            assertEquals(LearningState.LEARNING, log.stateAfter)
            assertTrue(log.intervalAfter == 0)
            assertTrue(log.durationMs >= 0)

            coVerify { engine.start(match { config -> config.recordingPath == null }) }
        }

    @Test
    fun `partial transcripts update the listening state`() = runTest(dispatcher) {
        val viewModel = viewModel()
        collectState(viewModel)

        viewModel.start()
        advanceUntilIdle()
        events.emit(AsrEvent.Ready(AsrEngine.WHISPER))
        events.emit(AsrEvent.Partial("الحمد لله"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.isListening)
        assertEquals("الحمد لله", state.partial)
        assertFalse(state.hasResult)
    }

    @Test
    fun `a recording is retained when enabled and removed on retry`() = runTest(dispatcher) {
        settings.value = settings.value.copy(saveRecordings = true)
        coEvery { engine.start(any()) } answers {
            val config = firstArg<AsrSessionConfig>()
            config.recordingPath?.let { path ->
                File(path).apply {
                    parentFile?.mkdirs()
                    writeBytes(byteArrayOf(1, 2, 3))
                }
            }
            AsrStartResult.Started
        }
        val viewModel = viewModel()
        collectState(viewModel)

        viewModel.start()
        advanceUntilIdle()
        val firstRecording = File(temp.root, "recordings").listFiles()!!.single()
        events.emit(AsrEvent.Final("الحمد لله رب العالمين"))
        advanceUntilIdle()

        assertEquals(firstRecording.absolutePath, viewModel.uiState.value.recordingPath)
        assertTrue(firstRecording.isFile)

        viewModel.retry()
        advanceUntilIdle()

        assertFalse(firstRecording.exists())
        assertNull(viewModel.uiState.value.recordingPath)
    }

    @Test
    fun `deleting a retained recording removes it from disk`() = runTest(dispatcher) {
        settings.value = settings.value.copy(saveRecordings = true)
        coEvery { engine.start(any()) } answers {
            firstArg<AsrSessionConfig>().recordingPath?.let { path ->
                File(path).apply {
                    parentFile?.mkdirs()
                    writeBytes(byteArrayOf(1, 2, 3))
                }
            }
            AsrStartResult.Started
        }
        val viewModel = viewModel()
        collectState(viewModel)

        viewModel.start()
        advanceUntilIdle()
        events.emit(AsrEvent.Final("الحمد لله رب العالمين"))
        advanceUntilIdle()
        val recording = File(checkNotNull(viewModel.uiState.value.recordingPath))

        viewModel.deleteRecording()
        advanceUntilIdle()

        assertFalse(recording.exists())
        assertNull(viewModel.uiState.value.recordingPath)
    }

    @Test
    fun `a start failure is surfaced and leaves no recording file`() = runTest(dispatcher) {
        settings.value = settings.value.copy(saveRecordings = true)
        coEvery { engine.start(any()) } returns AsrStartResult.Failed(AsrError.MODEL_MISSING)
        val viewModel = viewModel()
        collectState(viewModel)

        viewModel.start()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(AsrError.MODEL_MISSING, state.error)
        assertFalse(state.isStarting)
        assertFalse(state.isListening)
        assertTrue(File(temp.root, "recordings").listFiles().isNullOrEmpty())
    }

    @Test
    fun `cancel clears transient capture state and cancels the engine`() = runTest(dispatcher) {
        val viewModel = viewModel()
        collectState(viewModel)

        viewModel.start()
        advanceUntilIdle()
        events.emit(AsrEvent.Ready(AsrEngine.WHISPER))
        events.emit(AsrEvent.Partial("الحمد"))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isListening)

        viewModel.cancel()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isListening)
        assertFalse(state.isStarting)
        assertEquals("", state.partial)
        coVerify { engine.cancel() }
    }

    @Test
    fun `a save failure is surfaced without losing the result`() = runTest(dispatcher) {
        coEvery { reviewRepository.recordReview(any(), any(), any()) } throws
            IllegalStateException("db")
        val viewModel = viewModel()
        collectState(viewModel)

        viewModel.start()
        advanceUntilIdle()
        events.emit(AsrEvent.Final("الحمد لله رب العالمين"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.hasResult)
        assertFalse(state.isSaving)
        assertFalse(state.saved)
        assertTrue(state.saveFailed)
    }

    @Test
    fun `reveal toggles independently of the attempt`() = runTest(dispatcher) {
        val viewModel = viewModel()
        collectState(viewModel)

        assertFalse(viewModel.uiState.value.isRevealed)
        viewModel.toggleReveal()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isRevealed)
        viewModel.toggleReveal()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isRevealed)
    }

    private fun kotlinx.coroutines.test.TestScope.collectState(viewModel: ReciteViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()
    }

    private fun viewModel(): ReciteViewModel = ReciteViewModel(
        savedStateHandle = SavedStateHandle(mapOf("zekrId" to zekr.id)),
        context = context,
        engineFactory = factory,
        settingsRepository = settingsRepository,
        zekrRepository = zekrRepository,
        reviewRepository = reviewRepository,
        progressRepository = progressRepository,
        clock = Clock { now },
        idGenerator = IdGenerator { "review-1" }
    )
}
