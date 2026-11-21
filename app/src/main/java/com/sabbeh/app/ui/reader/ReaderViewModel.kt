package com.sabbeh.app.ui.reader

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.app.audio.AudioResolver
import com.sabbeh.app.audio.AudioSourceResult
import com.sabbeh.app.audio.PlaybackConnection
import com.sabbeh.app.audio.PlaybackRequest
import com.sabbeh.app.audio.PlaybackState
import com.sabbeh.core.model.AppSettings
import com.sabbeh.core.model.Book
import com.sabbeh.core.model.HideLevel
import com.sabbeh.core.model.ThemeMode
import com.sabbeh.core.model.Zekr
import com.sabbeh.domain.repository.BookRepository
import com.sabbeh.domain.repository.SettingsRepository
import com.sabbeh.domain.repository.ZekrRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ReaderAudioError {
    NO_AUDIO_ATTACHED,
    ATTACHED_AUDIO_UNAVAILABLE,
    PLAYBACK_FAILED
}

data class ReaderUiState(
    val isLoading: Boolean = true,
    val book: Book? = null,
    val azkar: List<Zekr> = emptyList(),
    val currentIndex: Int = 0,
    val currentZekr: Zekr? = null,
    val settings: AppSettings = AppSettings.Default,
    val playback: PlaybackState = PlaybackState(),
    val repeatTarget: Int = 1,
    val isResolvingAudio: Boolean = false,
    val audioError: ReaderAudioError? = null,
    val isRevealed: Boolean = false
) {
    val canAttachAudio: Boolean
        get() = book != null && !book.isBundled
}

private data class ReaderBaseState(
    val book: Book?,
    val azkar: List<Zekr>,
    val currentIndex: Int,
    val currentZekr: Zekr?,
    val settings: AppSettings,
    val playback: PlaybackState
)

@Suppress("LongParameterList", "TooManyFunctions")
@HiltViewModel
class ReaderViewModel
@Inject
constructor(
    savedStateHandle: SavedStateHandle,
    @param:ApplicationContext private val context: Context,
    private val bookRepository: BookRepository,
    private val zekrRepository: ZekrRepository,
    private val settingsRepository: SettingsRepository,
    private val audioResolver: AudioResolver,
    private val playbackConnection: PlaybackConnection
) : ViewModel() {
    private val bookId: String = savedStateHandle.get<String>("bookId").orEmpty()
    private val initialZekrId: String = savedStateHandle.get<String>("zekrId").orEmpty()
    private val selectedZekrId = MutableStateFlow(initialZekrId)
    private val repeatOverride = MutableStateFlow<Int?>(null)
    private val isResolvingAudio = MutableStateFlow(false)
    private val audioError = MutableStateFlow<ReaderAudioError?>(null)
    private val isRevealed = MutableStateFlow(false)

    private val baseState = combine(
        if (bookId.isBlank()) flowOf(null) else bookRepository.observeBook(bookId),
        if (bookId.isBlank()) flowOf(emptyList()) else zekrRepository.observeZekrs(bookId),
        settingsRepository.settings,
        playbackConnection.state,
        selectedZekrId
    ) { book, azkar, settings, playback, selectedId ->
        val index = azkar.indexOfFirst { it.id == selectedId }
            .takeIf { it >= 0 } ?: 0
        ReaderBaseState(
            book = book,
            azkar = azkar,
            currentIndex = index,
            currentZekr = azkar.getOrNull(index),
            settings = settings,
            playback = playback
        )
    }

    val uiState: StateFlow<ReaderUiState> = combine(
        baseState,
        repeatOverride,
        isResolvingAudio,
        audioError,
        isRevealed
    ) { base, repeat, resolving, error, revealed ->
        ReaderUiState(
            isLoading = false,
            book = base.book,
            azkar = base.azkar,
            currentIndex = base.currentIndex,
            currentZekr = base.currentZekr,
            settings = base.settings,
            playback = base.playback,
            repeatTarget = (repeat ?: base.currentZekr?.repeatCount ?: 1).coerceAtLeast(1),
            isResolvingAudio = resolving,
            audioError = error,
            isRevealed = revealed
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReaderUiState()
    )

    fun onPageSelected(index: Int) {
        val current = uiState.value
        val zekr = current.azkar.getOrNull(index) ?: return
        val changed = current.currentZekr?.id != zekr.id
        selectedZekrId.value = zekr.id
        if (changed) {
            playbackConnection.stop()
            repeatOverride.value = null
            audioError.value = null
            isRevealed.value = false
        }
    }

    fun togglePlayback() {
        val current = uiState.value
        val zekr = current.currentZekr ?: return
        if (current.isResolvingAudio) return

        val isCurrentZekrLoaded = current.playback.currentZekrId == zekr.id
        when {
            isCurrentZekrLoaded && current.playback.isPlaying -> playbackConnection.pause()
            isCurrentZekrLoaded && current.playback.error == null -> playbackConnection.resume()
            else -> resolveAndPlay(current, zekr)
        }
    }

    private fun resolveAndPlay(current: ReaderUiState, zekr: Zekr) {
        viewModelScope.launch {
            isResolvingAudio.value = true
            audioError.value = null
            if (current.playback.error != null) playbackConnection.stop()

            when (val source = audioResolver.resolve(zekr)) {
                is AudioSourceResult.Ready -> {
                    if (uiState.value.currentZekr?.id == zekr.id) {
                        playbackConnection.play(
                            PlaybackRequest(
                                zekrId = zekr.id,
                                uri = source.uri,
                                title = zekr.arabicText.take(MEDIA_TITLE_LENGTH),
                                artist = current.book?.title.orEmpty(),
                                targetRepeats = current.repeatTarget,
                                speed = current.settings.playbackSpeed
                            )
                        )
                    }
                }
                AudioSourceResult.NoAudioAttached -> {
                    audioError.value = ReaderAudioError.NO_AUDIO_ATTACHED
                }
                AudioSourceResult.AttachedAudioUnavailable -> {
                    audioError.value = ReaderAudioError.ATTACHED_AUDIO_UNAVAILABLE
                }
                is AudioSourceResult.Failure -> {
                    audioError.value = ReaderAudioError.PLAYBACK_FAILED
                }
            }
            isResolvingAudio.value = false
        }
    }

    fun adjustRepeat(delta: Int) {
        val current = uiState.value
        val target = (current.repeatTarget + delta).coerceIn(MIN_REPEAT, MAX_REPEAT)
        repeatOverride.value = target
        playbackConnection.setTargetRepeats(target)
    }

    fun toggleReveal() {
        isRevealed.update { !it }
    }

    fun attachAudio(uri: Uri) {
        val current = uiState.value.currentZekr ?: return
        if (!uiState.value.canAttachAudio) return
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        playbackConnection.stop()
        repeatOverride.value = null
        audioError.value = null
        viewModelScope.launch {
            val displayName = withContext(Dispatchers.IO) { queryDisplayName(uri) }
            val latest = zekrRepository.getZekr(current.id)
            if (latest != null) {
                zekrRepository.upsertZekr(
                    latest.copy(
                        audioUri = uri.toString(),
                        audioDisplayName = displayName
                    )
                )
            }
        }
    }

    fun removeAudio() {
        val current = uiState.value.currentZekr ?: return
        if (!uiState.value.canAttachAudio) return
        playbackConnection.stop()
        audioError.value = null
        viewModelScope.launch {
            val latest = zekrRepository.getZekr(current.id)
            if (latest != null) {
                zekrRepository.upsertZekr(
                    latest.copy(audioUri = null, audioDisplayName = null)
                )
            }
        }
    }

    fun setFontSize(fontSizeSp: Int) {
        updateSettings {
            it.copy(
                zekrFontSizeSp = fontSizeSp.coerceIn(
                    AppSettings.MIN_FONT_SIZE_SP,
                    AppSettings.MAX_FONT_SIZE_SP
                )
            )
        }
    }

    fun toggleTashkeel() {
        updateSettings { it.copy(showTashkeel = !it.showTashkeel) }
    }

    fun setHideLevel(hideLevel: HideLevel) {
        updateSettings { it.copy(defaultHideLevel = hideLevel) }
        isRevealed.value = false
    }

    fun setPlaybackSpeed(speed: Float) {
        val sanitized = speed.coerceIn(
            AppSettings.MIN_PLAYBACK_SPEED,
            AppSettings.MAX_PLAYBACK_SPEED
        )
        updateSettings { it.copy(playbackSpeed = sanitized) }
        playbackConnection.setSpeed(sanitized)
    }

    fun toggleNightMode() {
        updateSettings {
            it.copy(
                themeMode = if (it.themeMode == ThemeMode.DARK) {
                    ThemeMode.LIGHT
                } else {
                    ThemeMode.DARK
                }
            )
        }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        updateSettings { it.copy(themeMode = themeMode) }
    }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsRepository.update(transform)
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
        return runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    companion object {
        private const val MIN_REPEAT = 1
        private const val MAX_REPEAT = 1_000
        private const val MEDIA_TITLE_LENGTH = 120
    }
}
