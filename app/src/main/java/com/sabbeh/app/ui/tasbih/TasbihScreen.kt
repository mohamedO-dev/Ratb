@file:Suppress("LongMethod", "LongParameterList", "CyclomaticComplexMethod")

package com.sabbeh.app.ui.tasbih

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabbeh.app.R
import com.sabbeh.app.ui.common.VoiceErrorRow
import com.sabbeh.app.ui.common.VoiceLevelBar
import com.sabbeh.app.ui.common.VoiceMicButton
import com.sabbeh.app.ui.common.VoicePermissionRow
import com.sabbeh.app.ui.common.rememberTapVibrator
import java.text.NumberFormat

@Composable
fun TasbihScreen(modifier: Modifier = Modifier, viewModel: TasbihViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val vibrator = rememberTapVibrator()
    val phrases = stringArrayResource(R.array.tasbih_phrases)
    val phrase = phrases.getOrElse(state.phraseIndex) { phrases.first() }
    val countLabel = stringResource(R.string.tasbih_count_description, state.count)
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
                TasbihVoiceEffect.COUNTED -> vibrator.tap()
                TasbihVoiceEffect.COMPLETED -> vibrator.complete()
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

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("tasbih_screen"),
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            VoiceMicButton(
                enabled = state.voice.enabled,
                busy = state.voice.isStarting || state.voice.isStopping,
                onToggle = onMicToggle,
                startDescription = R.string.azkar_voice_start,
                stopDescription = R.string.azkar_voice_stop,
                modifier = Modifier.testTag("tasbih_mic_toggle")
            )
        },
        bottomBar = {
            if (state.voice.enabled || state.voice.error != null || permissionDenied) {
                TasbihVoiceBar(
                    state = state.voice,
                    phrase = phrase,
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .padding(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.tasbih_title),
                style = MaterialTheme.typography.headlineLarge
            )
            Text(
                text = stringResource(R.string.tasbih_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(phrases) { index, label ->
                    FilterChip(
                        selected = index == state.phraseIndex,
                        onClick = { viewModel.selectPhrase(index) },
                        label = { Text(label) }
                    )
                }
            }

            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Surface(
                    shape = CircleShape,
                    color = if (state.isComplete) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .size(250.dp)
                        .clickable(role = Role.Button) {
                            val completed = viewModel.tap()
                            if (completed) vibrator.complete() else vibrator.tap()
                        }
                        .semantics { contentDescription = countLabel }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = phrase,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        Text(
                            text = NumberFormat.getIntegerInstance().format(state.count),
                            style = MaterialTheme.typography.displayLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = state.target?.let {
                                stringResource(R.string.tasbih_target_progress, it)
                            } ?: stringResource(R.string.tasbih_free),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            state.target?.let { target ->
                LinearProgressIndicator(
                    progress = { state.count.coerceAtMost(target).toFloat() / target },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text(
                text = if (state.isComplete) {
                    stringResource(R.string.tasbih_complete)
                } else {
                    stringResource(R.string.tasbih_tap_hint)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )

            Text(
                text = stringResource(R.string.tasbih_total, state.total),
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                text = stringResource(R.string.tasbih_target_label),
                style = MaterialTheme.typography.titleSmall
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TasbihUiState.TARGETS.size) { index ->
                    val target = TasbihUiState.TARGETS[index]
                    FilterChip(
                        selected = state.target == target,
                        onClick = { viewModel.selectTarget(target) },
                        label = {
                            Text(target?.toString() ?: stringResource(R.string.tasbih_free))
                        }
                    )
                }
            }

            OutlinedButton(onClick = viewModel::reset, modifier = Modifier.fillMaxWidth()) {
                Icon(imageVector = Icons.Outlined.Refresh, contentDescription = null)
                Text(
                    text = stringResource(R.string.tasbih_reset),
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun TasbihVoiceBar(
    state: TasbihVoiceUiState,
    phrase: String,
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
                state.enabled -> TasbihVoiceStatus(state = state, phrase = phrase)
            }
        }
    }
}

@Composable
private fun TasbihVoiceStatus(state: TasbihVoiceUiState, phrase: String) {
    VoiceLevelBar(isListening = state.isListening, amplitude = state.amplitude)

    Text(
        text = if (state.isStarting) {
            stringResource(R.string.azkar_voice_preparing)
        } else {
            stringResource(R.string.tasbih_voice_listening, phrase)
        },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )

    state.outcome?.let { outcome ->
        val message = when {
            outcome.completed -> R.string.tasbih_voice_target_reached
            outcome.phraseIndex != null -> R.string.tasbih_voice_detected
            else -> R.string.tasbih_voice_not_detected
        }
        Text(
            text = stringResource(message, outcome.score),
            style = MaterialTheme.typography.labelMedium,
            color = if (outcome.phraseIndex != null) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}
