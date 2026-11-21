@file:Suppress("LongMethod")

package com.sabbeh.app.ui.asr

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabbeh.app.R
import com.sabbeh.core.model.AsrEngine
import com.sabbeh.domain.asr.AsrError

@Suppress("CyclomaticComplexMethod")
@Composable
fun AsrTestScreen(modifier: Modifier = Modifier, viewModel: AsrTestViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp)
            .testTag("asr_test_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.asr_test_title),
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = stringResource(R.string.asr_test_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.asr_test_engine, engineName(state.engine)),
            style = MaterialTheme.typography.labelLarge
        )

        Button(
            onClick = {
                when {
                    !hasPermission -> permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    state.isListening -> viewModel.stop()
                    else -> viewModel.start()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isStarting && !state.isStopping
        ) {
            Icon(
                imageVector = if (state.isListening || state.isStopping) {
                    Icons.Outlined.Stop
                } else {
                    Icons.Outlined.Mic
                },
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(
                    when {
                        state.isStopping -> R.string.asr_test_stopping
                        state.isListening -> R.string.asr_test_stop
                        else -> R.string.asr_test_start
                    }
                ),
                modifier = Modifier.padding(start = 8.dp, end = 8.dp)
            )
        }

        LinearProgressIndicator(
            progress = { state.amplitude },
            modifier = Modifier.fillMaxWidth()
        )
        if (state.isStarting) {
            Text(
                text = stringResource(R.string.asr_test_starting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (state.isListening || state.isStopping) {
            Text(
                text = stringResource(
                    if (state.isStopping) {
                        R.string.asr_test_stopping
                    } else {
                        R.string.asr_test_listening
                    }
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (!hasPermission) {
            PermissionCard(
                denied = permissionDenied,
                permanentlyDenied = permanentlyDenied,
                onRequest = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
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

        state.error?.let { error ->
            ErrorText(error)
        }

        if (state.silenceTimedOut && state.error == null) {
            Text(
                text = stringResource(R.string.asr_test_silence),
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
                        text = stringResource(R.string.asr_test_partial),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = state.partial,
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            }
        }

        state.finalText?.let { finalText ->
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.asr_test_final),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = finalText.ifBlank { stringResource(R.string.asr_test_no_result) },
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            }
        }

        if (state.engine == AsrEngine.VOSK) {
            Text(
                text = stringResource(R.string.asr_test_model_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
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
                text = stringResource(R.string.asr_test_permission_title),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = stringResource(R.string.asr_test_permission_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (denied) {
                Text(
                    text = stringResource(R.string.asr_test_permission_denied),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (permanentlyDenied) {
                    OutlinedButton(onClick = onOpenSettings) {
                        Text(stringResource(R.string.asr_test_open_settings))
                    }
                } else {
                    Button(onClick = onRequest) {
                        Text(stringResource(R.string.asr_test_grant))
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorText(error: AsrError) {
    Text(
        text = stringResource(
            when (error) {
                AsrError.PERMISSION_DENIED -> R.string.asr_error_permission
                AsrError.MODEL_MISSING -> R.string.asr_error_model_missing
                AsrError.MODEL_CORRUPT -> R.string.asr_error_model_corrupt
                AsrError.ENGINE_BUSY -> R.string.asr_error_busy
                AsrError.NO_SPEECH -> R.string.asr_error_no_speech
                AsrError.UNAVAILABLE -> R.string.asr_error_unavailable
                AsrError.INTERNAL -> R.string.asr_error_internal
            }
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error
    )
}

@Composable
private fun engineName(engine: AsrEngine): String = stringResource(
    when (engine) {
        AsrEngine.VOSK -> R.string.asr_engine_vosk
        AsrEngine.SYSTEM -> R.string.asr_engine_system
        AsrEngine.WHISPER -> R.string.asr_engine_whisper
    }
)
