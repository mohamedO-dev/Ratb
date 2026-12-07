@file:Suppress("LongMethod")

package com.ratb.app.ui.asr

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ratb.app.R
import com.ratb.core.model.AppSettings
import com.ratb.domain.asr.AsrDownloadError
import com.ratb.domain.asr.AsrDownloadState
import com.ratb.domain.asr.AsrModelStatus

@Composable
fun AsrSettingsCard(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onOpenTest: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AsrSettingsViewModel = hiltViewModel()
) {
    val models by viewModel.models.collectAsStateWithLifecycle()
    val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()

    OutlinedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_asr),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.settings_asr_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = stringResource(R.string.asr_nawah_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.asr_model_catalog),
                style = MaterialTheme.typography.titleSmall
            )
            models.filter { it.model.engine == settings.asrEngine }.forEach { status ->
                ModelRow(
                    status = status,
                    active = settings.asrModelId == status.model.id,
                    downloadState = downloadState,
                    onUse = {
                        onUpdateSettings { it.copy(asrModelId = status.model.id) }
                    },
                    onDownload = {
                        viewModel.download(status.model.id, settings.asrWifiOnly)
                    },
                    onCancel = viewModel::cancelDownload,
                    onDelete = {
                        if (settings.asrModelId == status.model.id) {
                            val fallback = models.firstOrNull {
                                it.installed && it.model.id != status.model.id
                            }?.model?.id
                            onUpdateSettings {
                                it.copy(asrModelId = fallback ?: it.asrModelId)
                            }
                        }
                        viewModel.delete(status.model.id)
                    }
                )
            }

            MicrophoneRow(
                selectedId = settings.asrMicDeviceId,
                onSelect = { id -> onUpdateSettings { it.copy(asrMicDeviceId = id) } }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.asr_wifi_only))
                    Text(
                        text = stringResource(R.string.asr_wifi_only_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.asrWifiOnly,
                    onCheckedChange = { checked ->
                        onUpdateSettings { it.copy(asrWifiOnly = checked) }
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.asr_save_recordings))
                    Text(
                        text = stringResource(R.string.asr_save_recordings_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.saveRecordings,
                    onCheckedChange = { checked ->
                        onUpdateSettings { it.copy(saveRecordings = checked) }
                    },
                    modifier = Modifier.testTag("asr_save_recordings")
                )
            }

            val failure = downloadState as? AsrDownloadState.Failed
            if (failure != null) {
                Text(
                    text = stringResource(
                        R.string.asr_download_failed,
                        downloadErrorText(failure.error)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            OutlinedButton(onClick = onOpenTest) {
                Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.asr_test_open),
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp)
                )
            }
        }
    }
}

/**
 * Points recognition at a specific input device. The stored
 * `AudioDeviceInfo.id` is resolved when a session starts, so an unplugged
 * headset falls back to the system default instead of failing the session.
 */
@Composable
private fun MicrophoneRow(selectedId: Int, onSelect: (Int) -> Unit) {
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    val devices = remember(selectedId, picking) {
        context.getSystemService(AudioManager::class.java)
            ?.getDevices(AudioManager.GET_DEVICES_INPUTS)
            ?.toList()
            .orEmpty()
    }
    val selected = devices.firstOrNull { device -> device.id == selectedId }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.asr_mic))
            Text(
                text = selected?.let { device -> micLabel(device) }
                    ?: stringResource(R.string.asr_mic_default),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(
            onClick = { picking = true },
            modifier = Modifier.testTag("asr_mic_change")
        ) {
            Text(stringResource(R.string.asr_mic_change))
        }
    }

    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(R.string.asr_mic_dialog_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MicOption(
                        label = stringResource(R.string.asr_mic_default),
                        selected = selected == null,
                        onClick = {
                            onSelect(AppSettings.DEFAULT_ASR_MIC_DEVICE_ID)
                            picking = false
                        }
                    )
                    devices.forEach { device ->
                        MicOption(
                            label = micLabel(device),
                            selected = device.id == selectedId,
                            onClick = {
                                onSelect(device.id)
                                picking = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { picking = false }) {
                    Text(stringResource(R.string.asr_mic_close))
                }
            }
        )
    }
}

@Composable
private fun MicOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = label,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

@Composable
private fun micLabel(device: AudioDeviceInfo): String {
    val kind = stringResource(
        when (device.type) {
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> R.string.asr_mic_builtin
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> R.string.asr_mic_wired
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET -> R.string.asr_mic_bluetooth
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> R.string.asr_mic_usb
            else -> R.string.asr_mic_other
        }
    )
    val name = device.productName?.toString().orEmpty()
    return if (name.isBlank() || name.equals(kind, ignoreCase = true)) {
        kind
    } else {
        "$kind · $name"
    }
}

@Suppress("LongParameterList", "CyclomaticComplexMethod")
@Composable
private fun ModelRow(
    status: AsrModelStatus,
    active: Boolean,
    downloadState: AsrDownloadState,
    onUse: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val modelId = status.model.id
    val progress = downloadState as? AsrDownloadState.Downloading
        ?: downloadState as? AsrDownloadState.Verifying
    val preparing = (downloadState as? AsrDownloadState.Preparing)?.modelId == modelId
    val busy = preparing ||
        (downloadState is AsrDownloadState.Downloading && downloadState.modelId == modelId) ||
        (downloadState is AsrDownloadState.Verifying && downloadState.modelId == modelId)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
                selected = active,
                onClick = onUse,
                enabled = status.installed && !busy
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = status.model.displayName,
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = stringResource(
                        R.string.asr_model_download_size,
                        Formatter.formatShortFileSize(context, status.model.downloadBytes)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when {
            status.installed -> {
                Text(
                    text = stringResource(
                        R.string.asr_model_installed_size,
                        Formatter.formatShortFileSize(
                            context,
                            status.installedBytes ?: status.model.installedBytes
                        )
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (active) {
                    Text(
                        text = stringResource(R.string.asr_model_active),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            status.isPartiallyDownloaded -> Text(
                text = stringResource(
                    R.string.asr_model_partial,
                    Formatter.formatShortFileSize(context, status.partialBytes ?: 0L)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> Text(
                text = stringResource(R.string.asr_model_not_downloaded),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (busy) {
            if (progress is AsrDownloadState.Downloading) {
                LinearProgressIndicator(
                    progress = { progress.progress },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(
                        R.string.asr_model_downloading,
                        (progress.progress * 100).toInt()
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
            } else if (progress is AsrDownloadState.Verifying || preparing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = stringResource(R.string.asr_model_verifying),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (busy) {
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.asr_model_cancel))
                }
            } else {
                if (!status.installed) {
                    TextButton(onClick = onDownload) {
                        Text(
                            stringResource(
                                if (status.isPartiallyDownloaded) {
                                    R.string.asr_model_resume
                                } else {
                                    R.string.asr_model_download
                                }
                            )
                        )
                    }
                }
                if (status.installed || status.isPartiallyDownloaded) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.asr_model_delete))
                    }
                }
            }
        }
    }
}

@Composable
private fun downloadErrorText(error: AsrDownloadError): String = stringResource(
    when (error) {
        AsrDownloadError.NO_NETWORK -> R.string.asr_error_no_network
        AsrDownloadError.WIFI_REQUIRED -> R.string.asr_error_wifi_required
        AsrDownloadError.INSUFFICIENT_SPACE -> R.string.asr_error_insufficient_space
        AsrDownloadError.HTTP -> R.string.asr_error_http
        AsrDownloadError.CHECKSUM_MISMATCH -> R.string.asr_error_checksum
        AsrDownloadError.MODEL_CORRUPT -> R.string.asr_error_corrupt
        AsrDownloadError.IO -> R.string.asr_error_io
        AsrDownloadError.UNKNOWN -> R.string.asr_error_unknown
    }
)
