@file:Suppress("LongMethod", "LongParameterList", "CyclomaticComplexMethod")

package com.sabbeh.app.ui.azkar

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FabPosition
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.sabbeh.app.R
import com.sabbeh.app.ui.common.VoiceErrorRow
import com.sabbeh.app.ui.common.VoiceLevelBar
import com.sabbeh.app.ui.common.VoiceMicButton
import com.sabbeh.app.ui.common.VoicePermissionRow
import com.sabbeh.app.ui.common.rememberTapVibrator
import com.sabbeh.app.ui.theme.ZekrFamily
import com.sabbeh.core.model.AppSettings
import com.sabbeh.core.model.Zekr
import kotlinx.coroutines.launch

/**
 * Shared body for the category route and the tabbed group route. The header is
 * kept fixed while the zekr list scrolls, so tabs stay reachable at all times.
 */
@Composable
internal fun AzkarCategoryScaffold(
    title: String,
    state: AzkarCategoryUiState,
    viewModel: AzkarCategoryViewModel,
    onOpenZekr: (bookId: String, zekrId: String) -> Unit,
    modifier: Modifier = Modifier,
    zekrFontSizeSp: Int = AppSettings.Default.zekrFontSizeSp,
    header: (@Composable () -> Unit)? = null,
    isLoading: Boolean = state.isLoading,
    screenTag: String = "azkar_category_screen"
) {
    val vibrator = rememberTapVibrator()
    val context = LocalContext.current
    val activity = LocalActivity.current

    var permissionDenied by remember { mutableStateOf(false) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    val hasPermission = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionDenied = !granted
        if (granted) {
            permanentlyDenied = false
            viewModel.startVoice()
        } else {
            permanentlyDenied = activity?.shouldShowRequestPermissionRationale(
                Manifest.permission.RECORD_AUDIO
            ) == false
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            permissionDenied = false
            permanentlyDenied = false
        }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopVoice() }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                AzkarVoiceEffect.PASSED -> vibrator.tap()
                AzkarVoiceEffect.COMPLETED -> vibrator.complete()
            }
        }
    }

    val onMicToggle: () -> Unit = {
        when {
            state.voice.enabled -> viewModel.stopVoice()
            hasPermission -> viewModel.startVoice()
            else -> permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val targetIndex = state.voice.target?.let { target ->
        state.zekrs.indexOfFirst { zekr -> zekr.id == target.zekrId }
    } ?: -1
    val targetZekr = state.zekrs.getOrNull(targetIndex)
    val countedIndex = state.voice.outcome
        ?.takeIf { it.passed }
        ?.let { outcome -> state.zekrs.indexOfFirst { it.id == outcome.zekrId } }
        ?: -1
    val completedZekrId = state.voice.outcome
        ?.takeIf { it.passed && it.completedZekr }
        ?.zekrId
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Follow the card that was just counted; once a zekr is finished, move on
    // to the next unfinished one. Fall back to the next target while no
    // repetition has landed yet (for example right after starting voice).
    LaunchedEffect(state.voice.enabled, countedIndex, completedZekrId, targetIndex) {
        if (!state.voice.enabled) return@LaunchedEffect
        val index = when {
            completedZekrId != null -> nextIncompleteZekrIndex(
                state.zekrs,
                state.counts,
                completedZekrId
            )
            countedIndex >= 0 -> countedIndex
            else -> targetIndex
        }
        if (index >= 0) listState.animateScrollToItem(index)
    }

    // Manual taps use the same rule: when the final repetition lands, slide to
    // the next zekr that still needs counting.
    val advanceAfterCount: (String) -> Unit = { zekrId ->
        val index = nextIncompleteZekrIndex(state.zekrs, state.counts, zekrId)
        if (index >= 0) scope.launch { listState.animateScrollToItem(index) }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(screenTag),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            VoiceMicButton(
                enabled = state.voice.enabled,
                busy = state.voice.isStarting || state.voice.isStopping,
                onToggle = onMicToggle,
                startDescription = R.string.azkar_voice_start,
                stopDescription = R.string.azkar_voice_stop,
                modifier = Modifier.testTag("azkar_mic_toggle")
            )
        },
        bottomBar = {
            if (state.voice.enabled || state.voice.error != null || permissionDenied) {
                AzkarVoiceBar(
                    state = state.voice,
                    targetZekr = targetZekr,
                    permissionDenied = permissionDenied,
                    permanentlyDenied = permanentlyDenied,
                    onGrant = {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onOpenSettings = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            )
                        )
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(text = title, style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = stringResource(R.string.azkar_category_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                header?.invoke()
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 0.dp,
                    bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isLoading) {
                    item {
                        CircularProgressIndicator(modifier = Modifier.padding(32.dp))
                    }
                } else if (state.zekrs.isEmpty()) {
                    item { EmptyAzkar() }
                } else {
                    items(state.zekrs, key = Zekr::id) { zekr ->
                        ZekrCounterCard(
                            zekr = zekr,
                            fontSizeSp = zekrFontSizeSp,
                            count = state.counts[zekr.id] ?: 0,
                            isVoiceTarget = state.voice.enabled &&
                                state.voice.target?.zekrId == zekr.id,
                            bookTitle = state.bookTitles[zekr.bookId].orEmpty(),
                            onCount = { viewModel.incrementCount(zekr.id) },
                            onCountCompleted = { advanceAfterCount(zekr.id) },
                            onReset = { viewModel.resetCount(zekr.id) },
                            onOpen = { onOpenZekr(zekr.bookId, zekr.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AzkarVoiceBar(
    state: AzkarVoiceUiState,
    targetZekr: Zekr?,
    permissionDenied: Boolean,
    permanentlyDenied: Boolean,
    onGrant: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(tonalElevation = 4.dp, shadowElevation = 6.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val error = state.error
            when {
                error != null -> VoiceErrorRow(
                    error = error,
                    onGrant = onGrant,
                    onOpenSettings = onOpenSettings
                )
                permissionDenied && !state.enabled -> VoicePermissionRow(
                    permanentlyDenied = permanentlyDenied,
                    onGrant = onGrant,
                    onOpenSettings = onOpenSettings
                )
                state.enabled -> VoiceStatus(state = state, targetZekr = targetZekr)
            }
        }
    }
}

@Composable
private fun VoiceStatus(state: AzkarVoiceUiState, targetZekr: Zekr?) {
    VoiceLevelBar(isListening = state.isListening, amplitude = state.amplitude)

    Text(
        text = stringResource(
            if (state.isStarting) {
                R.string.azkar_voice_preparing
            } else {
                R.string.azkar_voice_listening
            }
        ),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )

    val target = state.target
    if (target == null) {
        Text(
            text = stringResource(R.string.azkar_voice_all_done),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
        return
    }

    if (targetZekr != null) {
        Text(
            text = previewOf(targetZekr.arabicText),
            style = voiceTextStyle(),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("azkar_voice_target_text")
        )
    }

    Text(
        text = stringResource(R.string.azkar_voice_coverage, target.coverage),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    state.outcome?.let { outcome ->
        val message = when {
            outcome.completedZekr -> R.string.azkar_voice_done
            outcome.passed -> R.string.azkar_voice_passed
            else -> R.string.azkar_voice_retry
        }
        Text(
            text = stringResource(message, outcome.score),
            style = MaterialTheme.typography.labelMedium,
            color = if (outcome.passed) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun ZekrCounterCard(
    zekr: Zekr,
    fontSizeSp: Int,
    count: Int,
    isVoiceTarget: Boolean,
    bookTitle: String,
    onCount: () -> Unit,
    onCountCompleted: () -> Unit,
    onReset: () -> Unit,
    onOpen: () -> Unit
) {
    val vibrator = rememberTapVibrator()
    val target = zekr.repeatCount.coerceAtLeast(1)
    val completed = count >= target

    OutlinedCard(
        onClick = {
            if (completed) return@OutlinedCard
            onCount()
            if (count + 1 >= target) {
                vibrator.complete()
                onCountCompleted()
            } else {
                vibrator.tap()
            }
        },
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(
            if (isVoiceTarget) 2.dp else 1.dp,
            if (isVoiceTarget) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isVoiceTarget) {
                    Text(
                        text = stringResource(R.string.azkar_voice_current),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                } else if (bookTitle.isNotBlank()) {
                    Text(
                        text = bookTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (completed) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = stringResource(R.string.azkar_counter_done),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.repeat_badge, target),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Text(
                text = zekr.arabicText,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = ZekrFamily,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * ZEKR_LINE_HEIGHT_MULTIPLIER).sp
                ),
                textAlign = TextAlign.Start
            )

            zekr.sourceRef?.takeIf(String::isNotBlank)?.let { reference ->
                Text(
                    text = reference,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (target > 1) {
                LinearProgressIndicator(
                    progress = { (count.coerceAtMost(target)).toFloat() / target },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.azkar_counter_progress,
                        count.coerceAtMost(target),
                        target
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (completed) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.weight(1f)
                )
                if (count > 0) {
                    IconButton(onClick = onReset) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.azkar_counter_reset)
                        )
                    }
                }
                IconButton(onClick = onOpen) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                        contentDescription = stringResource(R.string.azkar_open_zekr)
                    )
                }
            }
        }
    }
}

/**
 * Index of the first zekr after [fromId] that still needs repetitions. Used to
 * move the list forward automatically once a zekr reaches its target. Returns
 * -1 when [fromId] is unknown or every following zekr is already complete.
 */
internal fun nextIncompleteZekrIndex(
    zekrs: List<Zekr>,
    counts: Map<String, Int>,
    fromId: String
): Int {
    val start = zekrs.indexOfFirst { it.id == fromId }
    if (start < 0) return -1
    return (start + 1 until zekrs.size).firstOrNull { index ->
        val zekr = zekrs[index]
        val target = zekr.repeatCount.coerceAtLeast(1)
        (counts[zekr.id] ?: 0) < target
    } ?: -1
}

private fun previewOf(text: String): String {
    val words = text.trim().split(Regex("\\s+"))
    val preview = words.take(VOICE_PREVIEW_WORDS).joinToString(" ")
    return if (words.size > VOICE_PREVIEW_WORDS) "$preview…" else preview
}

@Composable
private fun voiceTextStyle(): TextStyle = TextStyle(
    fontFamily = ZekrFamily,
    fontSize = 22.sp,
    lineHeight = 34.sp,
    textAlign = TextAlign.Start,
    textDirection = TextDirection.Rtl
)

private const val VOICE_PREVIEW_WORDS = 9
private const val ZEKR_LINE_HEIGHT_MULTIPLIER = 1.7f
