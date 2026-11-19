@file:Suppress("LongMethod", "LongParameterList", "TooManyFunctions")

package com.sabbeh.app.ui.reader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabbeh.app.R
import com.sabbeh.app.audio.PlaybackError
import com.sabbeh.core.arabic.ArabicTextFormatter
import com.sabbeh.core.model.AppSettings
import com.sabbeh.core.model.HideLevel
import com.sabbeh.core.model.ThemeMode
import com.sabbeh.core.model.Zekr
import kotlin.random.Random

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(modifier: Modifier = Modifier, viewModel: ReaderViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showSettings by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.togglePlayback()
    }
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(viewModel::attachAudio)
    }

    val requestPlayback: () -> Unit = {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.togglePlayback()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("reader_screen")
    ) {
        when {
            state.isLoading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            state.book == null -> {
                Text(
                    text = stringResource(R.string.book_not_found),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            state.azkar.isEmpty() -> {
                Text(
                    text = stringResource(R.string.book_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            else -> {
                val pagerState = rememberPagerState(
                    initialPage = state.currentIndex,
                    pageCount = { state.azkar.size }
                )
                LaunchedEffect(pagerState) {
                    snapshotFlow { pagerState.currentPage }.collect(viewModel::onPageSelected)
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    ReaderHeader(
                        title = state.book?.title.orEmpty(),
                        current = state.currentIndex + 1,
                        total = state.azkar.size
                    )

                    ReaderErrorBanner(
                        audioError = state.audioError,
                        playbackError = state.playback.error.takeIf {
                            state.playback.currentZekrId == state.currentZekr?.id
                        },
                        onInstallVoiceData = {
                            runCatching {
                                context.startActivity(
                                    Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                                )
                            }
                        },
                        onRemoveAttachedAudio = viewModel::removeAudio,
                        onRetry = viewModel::togglePlayback
                    )

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        key = { page -> state.azkar[page].id }
                    ) { page ->
                        val zekr = state.azkar[page]
                        ReaderPage(
                            index = page,
                            total = state.azkar.size,
                            zekr = zekr,
                            settings = state.settings,
                            isRevealed = state.isRevealed,
                            onReveal = viewModel::toggleReveal
                        )
                    }

                    ReaderControls(
                        state = state,
                        onPlayPause = requestPlayback,
                        onRepeatDelta = viewModel::adjustRepeat,
                        onAttachAudio = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                        onRemoveAudio = viewModel::removeAudio,
                        onOpenSettings = { showSettings = true },
                        onToggleNightMode = viewModel::toggleNightMode
                    )
                }
            }
        }
    }

    if (showSettings) {
        ReaderSettingsSheet(
            settings = state.settings,
            onDismiss = { showSettings = false },
            onFontSizeChange = viewModel::setFontSize,
            onToggleTashkeel = viewModel::toggleTashkeel,
            onHideLevelChange = viewModel::setHideLevel,
            onSpeedChange = viewModel::setPlaybackSpeed,
            onThemeChange = viewModel::setThemeMode
        )
    }
}

@Composable
private fun ReaderHeader(title: String, current: Int, total: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.reader_position, current, total),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ReaderErrorBanner(
    audioError: ReaderAudioError?,
    playbackError: PlaybackError?,
    onInstallVoiceData: () -> Unit,
    onRemoveAttachedAudio: () -> Unit,
    onRetry: () -> Unit
) {
    val message = when {
        audioError == ReaderAudioError.MISSING_TTS_VOICE -> R.string.reader_tts_missing_voice
        audioError == ReaderAudioError.ATTACHED_AUDIO_UNAVAILABLE ->
            R.string.reader_attached_audio_unavailable
        audioError == ReaderAudioError.TTS_FAILED -> R.string.reader_tts_failed
        playbackError != null -> R.string.reader_playback_failed
        else -> null
    } ?: return

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = stringResource(message), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    audioError == ReaderAudioError.MISSING_TTS_VOICE -> {
                        Button(onClick = onInstallVoiceData) {
                            Text(stringResource(R.string.reader_install_voice_data))
                        }
                    }
                    audioError == ReaderAudioError.ATTACHED_AUDIO_UNAVAILABLE -> {
                        TextButton(onClick = onRemoveAttachedAudio) {
                            Text(stringResource(R.string.reader_remove_audio))
                        }
                    }
                    else -> {
                        TextButton(onClick = onRetry) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderPage(
    index: Int,
    total: Int,
    zekr: Zekr,
    settings: AppSettings,
    isRevealed: Boolean,
    onReveal: () -> Unit
) {
    val formattedText = if (settings.showTashkeel) {
        zekr.arabicText
    } else {
        ArabicTextFormatter.stripTashkeel(zekr.arabicText)
    }
    val hidden = settings.defaultHideLevel != HideLevel.SHOW_ALL && !isRevealed
    val displayText = if (hidden) {
        conceal(formattedText, settings.defaultHideLevel, zekr.id)
    } else {
        formattedText
    }
    val fontFamily = FontFamily(
        Font(R.font.amiri_regular, FontWeight.Normal)
    )
    val textStyle = TextStyle(
        fontFamily = fontFamily,
        fontSize = settings.zekrFontSizeSp.sp,
        lineHeight = (settings.zekrFontSizeSp * LINE_HEIGHT_MULTIPLIER).sp,
        textAlign = TextAlign.Start,
        textDirection = TextDirection.Rtl
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.reader_zekr_position, index + 1, total),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = displayText,
            style = textStyle,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reader_zekr_text")
        )
        if (settings.defaultHideLevel != HideLevel.SHOW_ALL) {
            TextButton(onClick = onReveal, modifier = Modifier.testTag("reader_reveal")) {
                Text(
                    stringResource(
                        if (isRevealed) R.string.reader_hide_text else R.string.reader_reveal_text
                    )
                )
            }
        }
        if (zekr.repeatCount > 1) {
            Text(
                text = stringResource(R.string.repeat_badge, zekr.repeatCount),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary
            )
        }
        zekr.translation?.takeIf(String::isNotBlank)?.let { translation ->
            Text(text = translation, style = MaterialTheme.typography.bodyLarge)
        }
        zekr.explanation?.takeIf(String::isNotBlank)?.let { explanation ->
            Text(
                text = explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        zekr.sourceRef?.takeIf(String::isNotBlank)?.let { source ->
            Text(
                text = source,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        zekr.audioDisplayName?.takeIf(String::isNotBlank)?.let { name ->
            Text(
                text = stringResource(R.string.reader_attached_audio, name),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ReaderControls(
    state: ReaderUiState,
    onPlayPause: () -> Unit,
    onRepeatDelta: (Int) -> Unit,
    onAttachAudio: () -> Unit,
    onRemoveAudio: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleNightMode: () -> Unit
) {
    val zekr = state.currentZekr ?: return
    val completed = if (state.playback.currentZekrId == zekr.id) {
        state.playback.completedRepeats
    } else {
        0
    }
    val iteration = if (completed < state.repeatTarget) {
        completed + 1
    } else {
        state.repeatTarget
    }
    val isCurrentZekrLoaded = state.playback.currentZekrId == zekr.id
    val isPlaying = isCurrentZekrLoaded && state.playback.isPlaying
    val busy = state.isResolvingAudio ||
        (isCurrentZekrLoaded && state.playback.isPreparing)

    Surface(tonalElevation = 4.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("reader_play_pause")
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    } else {
                        Icon(
                            imageVector = if (isPlaying) {
                                Icons.Filled.Pause
                            } else {
                                Icons.Filled.PlayArrow
                            },
                            contentDescription = stringResource(
                                if (isPlaying) {
                                    R.string.cd_pause_playback
                                } else {
                                    R.string.cd_start_playback
                                }
                            ),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onRepeatDelta(-1) },
                        enabled = state.repeatTarget > 1
                    ) {
                        Icon(
                            Icons.Outlined.Remove,
                            contentDescription = stringResource(R.string.cd_decrease_repeat)
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.reader_repeat_progress,
                            iteration,
                            state.repeatTarget
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.testTag("reader_repeat_value")
                    )
                    IconButton(
                        onClick = { onRepeatDelta(1) },
                        enabled = state.repeatTarget < MAX_REPEAT
                    ) {
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = stringResource(R.string.cd_increase_repeat)
                        )
                    }
                }

                IconButton(
                    onClick = onAttachAudio,
                    enabled = state.canAttachAudio,
                    modifier = Modifier.testTag("reader_attach_audio")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MusicNote,
                        contentDescription = stringResource(R.string.cd_attach_audio)
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.cd_reader_settings)
                    )
                }
                IconButton(onClick = onToggleNightMode) {
                    Icon(
                        imageVector = if (state.settings.themeMode == ThemeMode.DARK) {
                            Icons.Filled.LightMode
                        } else {
                            Icons.Filled.DarkMode
                        },
                        contentDescription = stringResource(R.string.cd_toggle_night_mode)
                    )
                }
            }

            if (zekr.audioUri != null && state.canAttachAudio) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.GraphicEq,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = zekr.audioDisplayName
                            ?: stringResource(R.string.reader_attached_audio_generic),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onRemoveAudio) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.reader_remove_audio)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsSheet(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onFontSizeChange: (Int) -> Unit,
    onToggleTashkeel: () -> Unit,
    onHideLevelChange: (HideLevel) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onThemeChange: (ThemeMode) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.reader_settings_title),
                style = MaterialTheme.typography.titleLarge
            )

            Text(
                text = stringResource(R.string.reader_font_size),
                style = MaterialTheme.typography.titleSmall
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onFontSizeChange(settings.zekrFontSizeSp - FONT_STEP) },
                    enabled = settings.zekrFontSizeSp > AppSettings.MIN_FONT_SIZE_SP
                ) {
                    Icon(
                        Icons.Outlined.Remove,
                        contentDescription = stringResource(R.string.cd_decrease_font)
                    )
                }
                Text(
                    text = stringResource(R.string.reader_font_size_value, settings.zekrFontSizeSp),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(
                    onClick = { onFontSizeChange(settings.zekrFontSizeSp + FONT_STEP) },
                    enabled = settings.zekrFontSizeSp < AppSettings.MAX_FONT_SIZE_SP
                ) {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.cd_increase_font)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.reader_show_tashkeel),
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = settings.showTashkeel, onCheckedChange = { onToggleTashkeel() })
            }

            Text(
                text = stringResource(R.string.reader_hide_level),
                style = MaterialTheme.typography.titleSmall
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HideLevel.entries.forEach { level ->
                    FilterChip(
                        selected = settings.defaultHideLevel == level,
                        onClick = { onHideLevelChange(level) },
                        label = { Text(stringResource(hideLevelLabel(level))) }
                    )
                }
            }

            Text(
                text = stringResource(R.string.reader_playback_speed),
                style = MaterialTheme.typography.titleSmall
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SPEED_OPTIONS.forEach { speed ->
                    FilterChip(
                        selected = settings.playbackSpeed == speed,
                        onClick = { onSpeedChange(speed) },
                        label = { Text(speedLabel(speed)) }
                    )
                }
            }

            Text(
                text = stringResource(R.string.settings_appearance),
                style = MaterialTheme.typography.titleSmall
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { onThemeChange(mode) },
                        label = { Text(stringResource(themeLabel(mode))) }
                    )
                }
            }
        }
    }
}

private fun hideLevelLabel(level: HideLevel): Int = when (level) {
    HideLevel.SHOW_ALL -> R.string.hide_level_show_all
    HideLevel.RANDOM_25 -> R.string.hide_level_random_25
    HideLevel.RANDOM_50 -> R.string.hide_level_random_50
    HideLevel.RANDOM_75 -> R.string.hide_level_random_75
    HideLevel.HIDE_ALL -> R.string.hide_level_hide_all
    HideLevel.FIRST_WORD_HINT -> R.string.hide_level_first_word
}

private fun themeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

private fun speedLabel(speed: Float): String = "$speed×"

private fun conceal(text: String, level: HideLevel, seed: String): String {
    val words = text.trim().split(WHITESPACE).filter(String::isNotBlank)
    if (words.isEmpty()) return text
    return when (level) {
        HideLevel.SHOW_ALL -> text
        HideLevel.HIDE_ALL -> words.joinToString(separator = " ") { MASK }
        HideLevel.FIRST_WORD_HINT -> "${words.first()} …"
        HideLevel.RANDOM_25 -> concealRandom(words, PERCENT_25, seed, level)
        HideLevel.RANDOM_50 -> concealRandom(words, PERCENT_50, seed, level)
        HideLevel.RANDOM_75 -> concealRandom(words, PERCENT_75, seed, level)
    }
}

private fun concealRandom(
    words: List<String>,
    percent: Int,
    seed: String,
    level: HideLevel
): String {
    val random = Random(seed.hashCode() + level.ordinal * SEED_MULTIPLIER)
    return words.joinToString(separator = " ") { word ->
        if (random.nextInt(PERCENT_MAX) < percent) MASK else word
    }
}

private val WHITESPACE = Regex("\\s+")
private const val MASK = "••••"
private const val LINE_HEIGHT_MULTIPLIER = 1.7f
private const val FONT_STEP = 2
private const val MAX_REPEAT = 1_000
private const val SEED_MULTIPLIER = 31
private const val PERCENT_25 = 25
private const val PERCENT_50 = 50
private const val PERCENT_75 = 75
private const val PERCENT_MAX = 100
private val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
