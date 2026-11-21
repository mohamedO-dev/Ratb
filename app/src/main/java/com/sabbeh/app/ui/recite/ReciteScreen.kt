@file:Suppress("LongMethod", "LongParameterList", "TooManyFunctions")

package com.sabbeh.app.ui.recite

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabbeh.app.R
import com.sabbeh.core.arabic.ArabicConcealment
import com.sabbeh.core.arabic.ArabicTextFormatter
import com.sabbeh.core.arabic.FeedbackWord
import com.sabbeh.core.arabic.WordStatus
import com.sabbeh.core.model.HideLevel
import com.sabbeh.core.model.RecallGrade
import com.sabbeh.domain.asr.AsrError

@Composable
fun ReciteScreen(modifier: Modifier = Modifier, viewModel: ReciteViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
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
            viewModel.start()
        } else {
            permanentlyDenied = activity?.shouldShowRequestPermissionRationale(
                Manifest.permission.RECORD_AUDIO
            ) == false
        }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.cancel() }
    }

    val requestStart: () -> Unit = {
        if (hasPermission) {
            viewModel.start()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("recite_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.recite_title),
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = stringResource(R.string.recite_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        when {
            state.isLoading -> Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            state.zekr == null -> Text(
                text = stringResource(R.string.zekr_not_found),
                style = MaterialTheme.typography.bodyLarge
            )
            else -> ReciteContent(
                state = state,
                hasPermission = hasPermission,
                permissionDenied = permissionDenied,
                permanentlyDenied = permanentlyDenied,
                onRequestStart = requestStart,
                onRequestPermission = {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onOpenSettings = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                    )
                },
                onStop = viewModel::stop,
                onRetry = viewModel::retry,
                onToggleReveal = viewModel::toggleReveal,
                onDeleteRecording = viewModel::deleteRecording
            )
        }
    }
}

@Composable
private fun ReciteContent(
    state: ReciteUiState,
    hasPermission: Boolean,
    permissionDenied: Boolean,
    permanentlyDenied: Boolean,
    onRequestStart: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onToggleReveal: () -> Unit,
    onDeleteRecording: () -> Unit
) {
    val zekr = state.zekr ?: return
    val hidden = state.canConceal && !state.isRevealed

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.recite_expected),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            if (state.hasResult) {
                FeedbackText(
                    words = state.expectedWords,
                    hidden = hidden,
                    hideLevel = state.settings.defaultHideLevel,
                    seed = zekr.id,
                    showTashkeel = state.settings.showTashkeel,
                    fontSizeSp = state.settings.zekrFontSizeSp
                )
            } else {
                ExpectedText(
                    words = state.displayWords,
                    hidden = hidden,
                    hideLevel = state.settings.defaultHideLevel,
                    seed = zekr.id,
                    showTashkeel = state.settings.showTashkeel,
                    fontSizeSp = state.settings.zekrFontSizeSp
                )
            }
            if (state.canConceal) {
                TextButton(
                    onClick = onToggleReveal,
                    modifier = Modifier.testTag("recite_reveal")
                ) {
                    Text(
                        stringResource(
                            if (state.isRevealed) {
                                R.string.recite_hide_text
                            } else {
                                R.string.recite_reveal_text
                            }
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
        }
    }

    if (!hasPermission) {
        PermissionCard(
            denied = permissionDenied,
            permanentlyDenied = permanentlyDenied,
            onRequest = onRequestPermission,
            onOpenSettings = onOpenSettings
        )
    }

    ReciteStatus(
        state = state,
        hasPermission = hasPermission,
        onStart = onRequestStart,
        onStop = onStop
    )

    state.error?.let { error ->
        Text(
            text = stringResource(errorText(error)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }

    if (state.silenceTimedOut && !state.hasResult) {
        Text(
            text = stringResource(R.string.recite_silence),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }

    if (state.partial.isNotBlank()) {
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.recite_partial),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = state.partial,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
        }
    }

    if (state.hasResult) {
        ResultCard(
            state = state,
            onRetry = onRetry,
            onDeleteRecording = onDeleteRecording
        )
    }
}

@Composable
private fun ReciteStatus(
    state: ReciteUiState,
    hasPermission: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    when {
        state.isStarting -> {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(R.string.recite_starting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        state.isStopping -> {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(R.string.recite_stopping),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        state.isListening -> {
            LinearProgressIndicator(
                progress = { state.amplitude },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = stringResource(R.string.recite_listening),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            Button(
                onClick = onStop,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recite_stop")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Stop,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.recite_stop),
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp)
                )
            }
        }
        hasPermission && !state.hasResult -> Button(
            onClick = onStart,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("recite_start")
        ) {
            Icon(
                imageVector = Icons.Outlined.Mic,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.recite_start),
                modifier = Modifier.padding(start = 8.dp, end = 8.dp)
            )
        }
        else -> Unit
    }
}

@Composable
private fun ResultCard(state: ReciteUiState, onRetry: () -> Unit, onDeleteRecording: () -> Unit) {
    val match = state.match ?: return
    val summary = stringResource(
        R.string.recite_feedback_summary,
        match.matchedCount,
        match.nearMatchCount,
        match.missedCount,
        match.extraCount,
        match.score
    )

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(
                    if (match.passed) R.string.recite_passed else R.string.recite_failed
                ),
                style = MaterialTheme.typography.titleLarge,
                color = if (match.passed) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
            Text(
                text = stringResource(R.string.recite_score, match.score),
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = stringResource(R.string.recite_grade, gradeLabel(match.grade)),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = stringResource(
                    R.string.recite_counts,
                    match.matchedCount,
                    match.nearMatchCount,
                    match.missedCount,
                    match.extraCount
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { contentDescription = summary }
            )
            Text(
                text = stringResource(R.string.recite_legend),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = stringResource(R.string.recite_transcript),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            if (state.transcriptWords.isEmpty()) {
                Text(
                    text = state.transcript?.takeIf(String::isNotBlank)
                        ?: stringResource(R.string.recite_no_transcript),
                    style = MaterialTheme.typography.bodyLarge
                )
            } else {
                FeedbackText(
                    words = state.transcriptWords,
                    hidden = false,
                    hideLevel = state.settings.defaultHideLevel,
                    seed = state.zekr?.id.orEmpty(),
                    showTashkeel = state.settings.showTashkeel,
                    fontSizeSp = state.settings.zekrFontSizeSp
                )
            }

            if (state.durationMs > 0) {
                Text(
                    text = stringResource(R.string.recite_duration, state.durationMs / 1000),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            when {
                state.isSaving -> Text(
                    text = stringResource(R.string.recite_saving),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                state.saved -> Text(
                    text = stringResource(R.string.recite_saved),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                state.saveFailed -> Text(
                    text = stringResource(R.string.recite_save_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            state.recordingPath?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.recite_recording_saved),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDeleteRecording) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.recite_delete_recording),
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }

            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recite_retry")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.recite_retry),
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun ExpectedText(
    words: List<String>,
    hidden: Boolean,
    hideLevel: HideLevel,
    seed: String,
    showTashkeel: Boolean,
    fontSizeSp: Int
) {
    val display = words.map { word ->
        if (showTashkeel) word else ArabicTextFormatter.stripTashkeel(word)
    }
    val masked = if (hidden) ArabicConcealment.concealWords(display, hideLevel, seed) else display
    Text(
        text = masked.joinToString(separator = " "),
        style = zekrTextStyle(fontSizeSp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recite_expected_text")
    )
}

@Composable
private fun FeedbackText(
    words: List<FeedbackWord>,
    hidden: Boolean,
    hideLevel: HideLevel,
    seed: String,
    showTashkeel: Boolean,
    fontSizeSp: Int
) {
    val display = words.map { word ->
        if (showTashkeel) word.text else ArabicTextFormatter.stripTashkeel(word.text)
    }
    val masked = if (hidden) ArabicConcealment.concealWords(display, hideLevel, seed) else display
    val colors = feedbackColors()
    val annotated = buildAnnotatedString {
        words.forEachIndexed { index, word ->
            if (index > 0) append(" ")
            withStyle(feedbackStyle(word.status, colors)) {
                append(masked[index])
            }
        }
    }
    Text(
        text = annotated,
        style = zekrTextStyle(fontSizeSp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recite_feedback_text")
    )
}

@Composable
private fun feedbackColors(): Map<WordStatus, Color> = mapOf(
    WordStatus.MATCHED to MaterialTheme.colorScheme.primary,
    WordStatus.NEAR_MATCH to MaterialTheme.colorScheme.tertiary,
    WordStatus.MISSED to MaterialTheme.colorScheme.error,
    WordStatus.EXTRA to MaterialTheme.colorScheme.outline
)

private fun feedbackStyle(status: WordStatus, colors: Map<WordStatus, Color>): SpanStyle {
    val decoration = when (status) {
        WordStatus.MATCHED -> TextDecoration.None
        WordStatus.NEAR_MATCH -> TextDecoration.Underline
        WordStatus.MISSED, WordStatus.EXTRA -> TextDecoration.LineThrough
    }
    return SpanStyle(color = colors.getValue(status), textDecoration = decoration)
}

private fun zekrTextStyle(fontSizeSp: Int): TextStyle {
    val fontFamily = FontFamily(Font(R.font.amiri_regular, FontWeight.Normal))
    return TextStyle(
        fontFamily = fontFamily,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * LINE_HEIGHT_MULTIPLIER).sp,
        textAlign = TextAlign.Start,
        textDirection = TextDirection.Rtl
    )
}

@Composable
private fun PermissionCard(
    denied: Boolean,
    permanentlyDenied: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.recite_permission_title),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = stringResource(R.string.recite_permission_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (denied) {
                Text(
                    text = stringResource(R.string.recite_permission_denied),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (permanentlyDenied) {
                    OutlinedButton(onClick = onOpenSettings) {
                        Text(stringResource(R.string.recite_open_settings))
                    }
                } else {
                    Button(onClick = onRequest) {
                        Text(stringResource(R.string.recite_grant))
                    }
                }
            }
        }
    }
}

@Composable
private fun gradeLabel(grade: RecallGrade): String = stringResource(
    when (grade) {
        RecallGrade.AGAIN -> R.string.grade_again
        RecallGrade.HARD -> R.string.grade_hard
        RecallGrade.GOOD -> R.string.grade_good
        RecallGrade.EASY -> R.string.grade_easy
    }
)

private fun errorText(error: AsrError): Int = when (error) {
    AsrError.PERMISSION_DENIED -> R.string.asr_error_permission
    AsrError.MODEL_MISSING -> R.string.asr_error_model_missing
    AsrError.MODEL_CORRUPT -> R.string.asr_error_model_corrupt
    AsrError.ENGINE_BUSY -> R.string.asr_error_busy
    AsrError.NO_SPEECH -> R.string.asr_error_no_speech
    AsrError.UNAVAILABLE -> R.string.asr_error_unavailable
    AsrError.INTERNAL -> R.string.asr_error_internal
}

private const val LINE_HEIGHT_MULTIPLIER = 1.7f
