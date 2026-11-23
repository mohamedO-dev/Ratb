@file:Suppress("LongMethod")

package com.sabbeh.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabbeh.app.AppLocale
import com.sabbeh.app.R
import com.sabbeh.app.ui.asr.AsrSettingsCard
import com.sabbeh.app.ui.settings.BackupStatus
import com.sabbeh.app.ui.settings.BackupViewModel
import com.sabbeh.core.model.AppSettings
import com.sabbeh.core.model.HideLevel
import com.sabbeh.core.model.ThemeMode

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onOpenAsrTest: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .testTag("settings_screen"),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineLarge
        )
        Text(
            text = stringResource(R.string.settings_placeholder),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LanguageCard()
        AppearanceCard(settings, onUpdateSettings)
        ReaderDefaultsCard(settings, onUpdateSettings)
        SchedulerCard(settings, onUpdateSettings)
        AsrSettingsCard(
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onOpenTest = onOpenAsrTest
        )
        BackupCard()
    }
}

@Composable
private fun BackupCard(viewModel: BackupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pendingUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::export) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> pendingUri = uri }

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_backup),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.settings_backup_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { exportLauncher.launch("sabbeh-backup.json") },
                    enabled = !state.isWorking
                ) {
                    Text(stringResource(R.string.settings_backup_export))
                }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json")) },
                    enabled = !state.isWorking
                ) {
                    Text(stringResource(R.string.settings_backup_import))
                }
            }
            when {
                state.isWorking -> Text(
                    text = stringResource(R.string.settings_backup_working),
                    style = MaterialTheme.typography.bodySmall
                )
                state.status == BackupStatus.EXPORTED -> Text(
                    text = stringResource(R.string.settings_backup_exported),
                    style = MaterialTheme.typography.bodySmall
                )
                state.status == BackupStatus.IMPORTED -> Text(
                    text = stringResource(
                        R.string.settings_backup_imported,
                        state.importedItems
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
                state.status == BackupStatus.FAILED -> Text(
                    text = stringResource(R.string.settings_backup_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    pendingUri?.let { uri ->
        AlertDialog(
            onDismissRequest = {
                pendingUri = null
                viewModel.clearStatus()
            },
            title = { Text(stringResource(R.string.settings_backup_confirm_title)) },
            text = { Text(stringResource(R.string.settings_backup_confirm_body)) },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = {
                            pendingUri = null
                            viewModel.import(uri, replaceExisting = false)
                        }
                    ) {
                        Text(stringResource(R.string.settings_backup_merge))
                    }
                    TextButton(
                        onClick = {
                            pendingUri = null
                            viewModel.import(uri, replaceExisting = true)
                        }
                    ) {
                        Text(stringResource(R.string.settings_backup_replace))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUri = null }) {
                    Text(stringResource(R.string.settings_backup_cancel))
                }
            }
        )
    }
}

@Composable
private fun SchedulerCard(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onUpdateSettings { it.copy(notificationsEnabled = granted) }
    }
    fun toggleNotifications(enabled: Boolean) {
        if (!enabled) {
            onUpdateSettings { it.copy(notificationsEnabled = false) }
            return
        }
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onUpdateSettings { it.copy(notificationsEnabled = true) }
        }
    }

    OutlinedCard(modifier = Modifier.testTag("settings_scheduler")) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_scheduler),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.settings_scheduler_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StepperRow(
                label = stringResource(R.string.settings_new_per_day),
                value = settings.newPerDay,
                onDelta = { delta ->
                    onUpdateSettings {
                        it.copy(
                            newPerDay = (it.newPerDay + delta)
                                .coerceIn(0, AppSettings.MAX_NEW_PER_DAY)
                        )
                    }
                },
                min = 0,
                max = AppSettings.MAX_NEW_PER_DAY
            )
            StepperRow(
                label = stringResource(R.string.settings_reviews_per_day),
                value = settings.reviewsPerDay,
                onDelta = { delta ->
                    onUpdateSettings {
                        it.copy(
                            reviewsPerDay = (it.reviewsPerDay + delta)
                                .coerceIn(0, AppSettings.MAX_REVIEWS_PER_DAY)
                        )
                    }
                },
                min = 0,
                max = AppSettings.MAX_REVIEWS_PER_DAY
            )
            StepperRow(
                label = stringResource(R.string.settings_day_start),
                value = settings.dayStartHour,
                onDelta = { delta ->
                    onUpdateSettings {
                        it.copy(
                            dayStartHour = (it.dayStartHour + delta)
                                .coerceIn(
                                    AppSettings.MIN_DAY_START_HOUR,
                                    AppSettings.MAX_DAY_START_HOUR
                                )
                        )
                    }
                },
                min = AppSettings.MIN_DAY_START_HOUR,
                max = AppSettings.MAX_DAY_START_HOUR,
                formatted = { hour -> stringResource(R.string.settings_hour_value, hour) }
            )
            StepperRow(
                label = stringResource(R.string.settings_reminder),
                value = settings.reminderHour,
                onDelta = { delta ->
                    onUpdateSettings {
                        it.copy(reminderHour = (it.reminderHour + delta).coerceIn(0, 23))
                    }
                },
                min = 0,
                max = 23,
                formatted = { hour -> stringResource(R.string.settings_hour_value, hour) }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_notifications),
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = settings.notificationsEnabled,
                    onCheckedChange = ::toggleNotifications
                )
            }
        }
    }
}

@Suppress("LongParameterList")
@Composable
private fun StepperRow(
    label: String,
    value: Int,
    onDelta: (Int) -> Unit,
    min: Int,
    max: Int,
    formatted: @Composable (Int) -> String = { it.toString() }
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, modifier = Modifier.weight(1f))
        IconButton(onClick = { onDelta(-1) }, enabled = value > min) {
            Icon(
                imageVector = Icons.Outlined.Remove,
                contentDescription = stringResource(R.string.cd_decrease_value)
            )
        }
        Text(
            text = formatted(value),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag("stepper_value")
        )
        IconButton(onClick = { onDelta(1) }, enabled = value < max) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = stringResource(R.string.cd_increase_value)
            )
        }
    }
}

@Composable
private fun LanguageCard() {
    val activity = LocalActivity.current
    val language = remember(activity) {
        activity?.let(AppLocale::current) ?: AppLocale.ARABIC
    }

    OutlinedCard {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_language),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.settings_language_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = language == AppLocale.ARABIC,
                    onClick = { activity?.let { AppLocale.set(it, AppLocale.ARABIC) } },
                    label = { Text(stringResource(R.string.language_arabic)) }
                )
                FilterChip(
                    selected = language == AppLocale.ENGLISH,
                    onClick = { activity?.let { AppLocale.set(it, AppLocale.ENGLISH) } },
                    label = { Text(stringResource(R.string.language_english)) }
                )
            }
        }
    }
}

@Composable
private fun AppearanceCard(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    OutlinedCard {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_appearance),
                style = MaterialTheme.typography.titleMedium
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = {
                            onUpdateSettings { it.copy(themeMode = mode) }
                        },
                        label = { Text(stringResource(themeLabel(mode))) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderDefaultsCard(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    OutlinedCard {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_reader_defaults),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.settings_reader_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = stringResource(R.string.reader_font_size),
                style = MaterialTheme.typography.titleSmall
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        onUpdateSettings {
                            it.copy(
                                zekrFontSizeSp = (it.zekrFontSizeSp - SETTINGS_FONT_STEP)
                                    .coerceAtLeast(AppSettings.MIN_FONT_SIZE_SP)
                            )
                        }
                    },
                    enabled = settings.zekrFontSizeSp > AppSettings.MIN_FONT_SIZE_SP
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Remove,
                        contentDescription = stringResource(R.string.cd_decrease_font)
                    )
                }
                Text(
                    text = stringResource(R.string.reader_font_size_value, settings.zekrFontSizeSp),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(
                    onClick = {
                        onUpdateSettings {
                            it.copy(
                                zekrFontSizeSp = (it.zekrFontSizeSp + SETTINGS_FONT_STEP)
                                    .coerceAtMost(AppSettings.MAX_FONT_SIZE_SP)
                            )
                        }
                    },
                    enabled = settings.zekrFontSizeSp < AppSettings.MAX_FONT_SIZE_SP
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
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
                Switch(
                    checked = settings.showTashkeel,
                    onCheckedChange = { checked ->
                        onUpdateSettings { it.copy(showTashkeel = checked) }
                    }
                )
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
                        onClick = {
                            onUpdateSettings { it.copy(defaultHideLevel = level) }
                        },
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
                SETTINGS_SPEEDS.forEach { speed ->
                    FilterChip(
                        selected = settings.playbackSpeed == speed,
                        onClick = {
                            onUpdateSettings { it.copy(playbackSpeed = speed) }
                        },
                        label = { Text("$speed×") }
                    )
                }
            }
        }
    }
}

private fun themeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

private fun hideLevelLabel(level: HideLevel): Int = when (level) {
    HideLevel.SHOW_ALL -> R.string.hide_level_show_all
    HideLevel.RANDOM_25 -> R.string.hide_level_random_25
    HideLevel.RANDOM_50 -> R.string.hide_level_random_50
    HideLevel.RANDOM_75 -> R.string.hide_level_random_75
    HideLevel.HIDE_ALL -> R.string.hide_level_hide_all
    HideLevel.FIRST_WORD_HINT -> R.string.hide_level_first_word
}

private const val SETTINGS_FONT_STEP = 2
private val SETTINGS_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
