@file:Suppress("LongMethod")

package com.sabbeh.app.ui.asr

import android.text.format.Formatter
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabbeh.app.R
import com.sabbeh.core.model.AppSettings
import com.sabbeh.core.model.AsrEngine
import com.sabbeh.domain.asr.AsrDownloadError
import com.sabbeh.domain.asr.AsrDownloadState
import com.sabbeh.domain.asr.AsrModelCatalog
import com.sabbeh.domain.asr.AsrModelStatus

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
                text = stringResource(R.string.settings_asr_engine),
                style = MaterialTheme.typography.titleSmall
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SELECTABLE_ENGINES.forEach { engine ->
                    FilterChip(
                        selected = settings.asrEngine == engine,
                        onClick = {
                            onUpdateSettings { current ->
                                current.copy(
                                    asrEngine = engine,
                                    asrModelId = AsrModelCatalog.defaultFor(engine)?.id
                                        ?: current.asrModelId
                                )
                            }
                        },
                        label = { Text(engineLabel(engine)) }
                    )
                }
            }

            if (settings.asrEngine == AsrEngine.SYSTEM) {
                Text(
                    text = stringResource(R.string.asr_engine_system_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (settings.asrEngine != AsrEngine.SYSTEM) {
                if (settings.asrEngine == AsrEngine.VOSK) {
                    Text(
                        text = stringResource(R.string.asr_vosk_accuracy_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (settings.asrEngine == AsrEngine.NAWAH) {
                    Text(
                        text = stringResource(R.string.asr_nawah_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
private fun engineLabel(engine: AsrEngine): String = stringResource(
    when (engine) {
        AsrEngine.VOSK -> R.string.asr_engine_vosk
        AsrEngine.NAWAH -> R.string.asr_engine_nawah
        AsrEngine.SYSTEM -> R.string.asr_engine_system
    }
)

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

private val SELECTABLE_ENGINES = listOf(
    AsrEngine.NAWAH,
    AsrEngine.VOSK,
    AsrEngine.SYSTEM
)
