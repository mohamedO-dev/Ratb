package com.sabbeh.app.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sabbeh.app.R
import com.sabbeh.domain.asr.AsrError

/** Shared bottom-center microphone toggle for voice counters. */
@Suppress("LongParameterList")
@Composable
fun VoiceMicButton(
    enabled: Boolean,
    busy: Boolean,
    onToggle: () -> Unit,
    @StringRes startDescription: Int,
    @StringRes stopDescription: Int,
    modifier: Modifier = Modifier
) {
    val container = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val content = if (enabled) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    FloatingActionButton(
        onClick = onToggle,
        modifier = modifier,
        containerColor = container,
        contentColor = content
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp,
                color = content
            )
        } else {
            Icon(
                imageVector = if (enabled) Icons.Outlined.Stop else Icons.Outlined.Mic,
                contentDescription = stringResource(
                    if (enabled) stopDescription else startDescription
                )
            )
        }
    }
}

/** Listening level meter shared by the voice counter screens. */
@Composable
fun VoiceLevelBar(isListening: Boolean, amplitude: Float) {
    if (isListening) {
        LinearProgressIndicator(
            progress = { amplitude },
            modifier = Modifier.fillMaxWidth()
        )
    } else {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun VoicePermissionRow(
    permanentlyDenied: Boolean,
    onGrant: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Text(
        text = stringResource(
            if (permanentlyDenied) {
                R.string.azkar_voice_permission_denied
            } else {
                R.string.azkar_voice_permission
            }
        ),
        style = MaterialTheme.typography.bodyMedium
    )
    if (permanentlyDenied) {
        TextButton(onClick = onOpenSettings) {
            Text(stringResource(R.string.azkar_voice_open_settings))
        }
    } else {
        TextButton(onClick = onGrant) {
            Text(stringResource(R.string.azkar_voice_grant))
        }
    }
}

@Composable
fun VoiceErrorRow(error: AsrError, onGrant: () -> Unit, onOpenSettings: () -> Unit) {
    Text(
        text = stringResource(asrErrorText(error)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error
    )
    if (error == AsrError.PERMISSION_DENIED) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onGrant) {
                Text(stringResource(R.string.azkar_voice_grant))
            }
            TextButton(onClick = onOpenSettings) {
                Text(stringResource(R.string.azkar_voice_open_settings))
            }
        }
    }
}

@StringRes
fun asrErrorText(error: AsrError): Int = when (error) {
    AsrError.PERMISSION_DENIED -> R.string.asr_error_permission
    AsrError.MODEL_MISSING -> R.string.asr_error_model_missing
    AsrError.MODEL_CORRUPT -> R.string.asr_error_model_corrupt
    AsrError.ENGINE_BUSY -> R.string.asr_error_busy
    AsrError.NO_SPEECH -> R.string.asr_error_no_speech
    AsrError.UNAVAILABLE -> R.string.asr_error_unavailable
    AsrError.INTERNAL -> R.string.asr_error_internal
}
