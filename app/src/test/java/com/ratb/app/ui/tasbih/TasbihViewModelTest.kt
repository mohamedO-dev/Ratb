package com.ratb.app.ui.tasbih

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import com.ratb.app.R
import com.ratb.core.model.AppSettings
import com.ratb.core.model.AsrEngine
import com.ratb.data.asr.AsrEngineFactory
import com.ratb.domain.asr.AsrEvent
import com.ratb.domain.asr.AsrStartResult
import com.ratb.domain.asr.SpeechRecognizerEngine
import com.ratb.domain.repository.SettingsRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TasbihViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val phrases = listOf(
        "الحمد لله",
        "الله أكبر",
        "سبحان الله",
        "سبحان الله وبحمده"
    )

    private lateinit var viewModel: TasbihViewModel
    private lateinit var events: MutableSharedFlow<AsrEvent>

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        events = MutableSharedFlow(extraBufferCapacity = 16)
        val engine = mockk<SpeechRecognizerEngine>(relaxed = true)
        every { engine.events } returns events
        coEvery { engine.start(any()) } returns AsrStartResult.Started

        val prefs = mockk<SharedPreferences>(relaxed = true)
        every { prefs.getInt("target", any()) } returns 33
        val phraseResources = mockk<Resources>()
        every {
            phraseResources.getStringArray(R.array.tasbih_phrases_arabic)
        } returns phrases.toTypedArray()
        val context = mockk<Context>(relaxed = true)
        every { context.resources } returns phraseResources
        every { context.getSharedPreferences(any(), any()) } returns prefs
        val factory = mockk<AsrEngineFactory>()
        every { factory.create(any()) } returns engine
        val settingsRepository = mockk<SettingsRepository>()
        val settingsFlow = flowOf(AppSettings(asrEngine = AsrEngine.NAWAH))
        every { settingsRepository.settings } returns settingsFlow
        viewModel = TasbihViewModel(context, factory, settingsRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `tap at the target selects the next visible dhikr`() {
        repeat(33) { viewModel.tap() }

        assertEquals(33, viewModel.uiState.value.counts[0])
        assertEquals(1, viewModel.uiState.value.phraseIndex)
    }

    @Test
    fun `tap at the last visible dhikr wraps to the first`() {
        viewModel.selectPhrase(3)
        repeat(33) { viewModel.tap() }

        assertEquals(0, viewModel.uiState.value.phraseIndex)
    }

    @Test
    fun `tap on an already completed dhikr starts a new cycle`() {
        repeat(33) { viewModel.tap() }
        assertEquals(1, viewModel.uiState.value.phraseIndex)

        viewModel.selectPhrase(0)
        viewModel.tap()

        assertEquals(1, viewModel.uiState.value.counts[0])
        assertEquals(0, viewModel.uiState.value.phraseIndex)
    }

    @Test
    fun `voice keeps counting the same dhikr across utterances`() = runTest(dispatcher) {
        viewModel.selectTarget(null)
        startVoice()

        emitPartial("الحمد لله")
        assertEquals(1, viewModel.uiState.value.counts[0])

        emitFinal("الحمد لله")
        emitPartial("الحمد لله")

        assertEquals(2, viewModel.uiState.value.counts[0])
        stopVoice()
    }

    @Test
    fun `voice reaching the target advances and drops extra repetitions`() = runTest(dispatcher) {
        viewModel.selectTarget(2)
        startVoice()

        emitPartial("الحمد لله الحمد لله الحمد لله")

        assertEquals(2, viewModel.uiState.value.counts[0])
        assertEquals(1, viewModel.uiState.value.phraseIndex)
        stopVoice()
    }

    @Test
    fun `long dhikr does not complete its short prefix`() = runTest(dispatcher) {
        viewModel.selectTarget(2)
        viewModel.selectPhrase(2)
        startVoice()

        emitPartial("سبحان الله وبحمده سبحان الله وبحمده")

        assertEquals(0, viewModel.uiState.value.counts[2] ?: 0)
        assertEquals(2, viewModel.uiState.value.counts[3])
        // The long phrase completed and advanced; the short prefix did not.
        assertEquals(0, viewModel.uiState.value.phraseIndex)
        stopVoice()
    }

    @Test
    fun `manual switch keeps the voice session listening`() = runTest(dispatcher) {
        startVoice()
        viewModel.selectPhrase(1)

        emitPartial("الحمد لله")

        assertTrue(viewModel.uiState.value.voice.enabled)
        assertEquals(1, viewModel.uiState.value.counts[0])
        stopVoice()
    }

    @Test
    fun `a paused long dhikr replaces the short count`() = runTest(dispatcher) {
        viewModel.selectTarget(null)
        startVoice()

        emitFinal("سبحان الله")
        assertEquals(1, viewModel.uiState.value.counts[2])

        emitFinal("وبحمده")

        assertEquals(0, viewModel.uiState.value.counts[2] ?: 0)
        assertEquals(1, viewModel.uiState.value.counts[3])
        stopVoice()
    }

    @Test
    fun `a split conjunction still upgrades the short count`() = runTest(dispatcher) {
        viewModel.selectTarget(null)
        startVoice()

        emitFinal("سبحان الله")
        emitFinal("و بحمده")

        assertEquals(0, viewModel.uiState.value.counts[2] ?: 0)
        assertEquals(1, viewModel.uiState.value.counts[3])
        stopVoice()
    }

    @Test
    fun `a separate short dhikr followed by the full long one counts both`() = runTest(dispatcher) {
        viewModel.selectTarget(null)
        startVoice()

        emitFinal("سبحان الله")
        emitFinal("سبحان الله وبحمده")

        assertEquals(1, viewModel.uiState.value.counts[2])
        assertEquals(1, viewModel.uiState.value.counts[3])
        stopVoice()
    }

    @Test
    fun `a paused custom prefix pair replaces the short count`() = runTest(dispatcher) {
        viewModel.selectTarget(null)
        viewModel.addCustomPhrase("يا الله")
        viewModel.addCustomPhrase("يا الله يا رحيم")
        startVoice()

        emitFinal("يا الله")
        assertEquals(1, viewModel.uiState.value.counts[4])

        emitFinal("يا رحيم")

        assertEquals(0, viewModel.uiState.value.counts[4] ?: 0)
        assertEquals(1, viewModel.uiState.value.counts[5])
        stopVoice()
    }

    @Test
    fun `adding an equivalent dhikr reveals the existing one`() {
        viewModel.addCustomPhrase("سُبْحَانَ اللَّهِ")

        assertTrue(viewModel.uiState.value.customPhrases.isEmpty())
        assertTrue(2 in viewModel.uiState.value.visiblePhrases)
        assertEquals(2, viewModel.uiState.value.phraseIndex)

        viewModel.addCustomPhrase("سبحان الله و بحمده")

        assertTrue(viewModel.uiState.value.customPhrases.isEmpty())
        assertEquals(3, viewModel.uiState.value.phraseIndex)
    }

    private fun TestScope.startVoice() {
        viewModel.startVoice()
        advanceUntilIdle()
    }

    private fun TestScope.stopVoice() {
        viewModel.stopVoice()
        advanceUntilIdle()
    }

    private suspend fun TestScope.emitPartial(text: String) {
        events.emit(AsrEvent.Partial(text))
        advanceUntilIdle()
    }

    private suspend fun TestScope.emitFinal(text: String) {
        events.emit(AsrEvent.Final(text))
        advanceUntilIdle()
    }
}
