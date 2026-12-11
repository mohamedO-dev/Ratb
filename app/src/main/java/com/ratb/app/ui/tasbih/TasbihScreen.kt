@file:Suppress("LongMethod", "LongParameterList", "CyclomaticComplexMethod")

package com.ratb.app.ui.tasbih

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ratb.app.R
import com.ratb.app.ui.common.LocalMicActionState
import com.ratb.app.ui.common.VoiceErrorRow
import com.ratb.app.ui.common.VoiceLevelBar
import com.ratb.app.ui.common.VoicePermissionRow
import com.ratb.app.ui.common.rememberCountFeedback
import java.text.NumberFormat
import kotlin.math.abs

@Composable
fun TasbihScreen(modifier: Modifier = Modifier, viewModel: TasbihViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val feedback = rememberCountFeedback()
    val builtInPhrases = stringArrayResource(R.array.tasbih_phrases)
    val phrases = remember(builtInPhrases, state.customPhrases) {
        builtInPhrases.toList() + state.customPhrases
    }
    val canonicalPhrasesRaw = stringArrayResource(R.array.tasbih_phrases_arabic)
    val canonicalPhrases = remember(canonicalPhrasesRaw, state.customPhrases) {
        canonicalPhrasesRaw.toList() + state.customPhrases
    }
    val phrase = remember(phrases, state.phraseIndex) {
        phrases.getOrElse(state.phraseIndex) { phrases.firstOrNull().orEmpty() }
    }
    val visibleOrder = state.visibleOrder
    val countLabel = stringResource(R.string.tasbih_count_description, state.count)
    val context = LocalContext.current
    val activity = LocalActivity.current
    val micState = LocalMicActionState.current

    var showPhraseManager by remember { mutableStateOf(false) }
    var showAddPhrase by remember { mutableStateOf(false) }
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

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                TasbihVoiceEffect.COUNTED -> feedback.tap()
                TasbihVoiceEffect.COMPLETED -> feedback.complete()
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

    SideEffect {
        micState?.action = onMicToggle
        micState?.active = state.voice.enabled
    }
    DisposableEffect(Unit) {
        onDispose {
            micState?.action = null
            micState?.active = false
            viewModel.stopVoice()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 16.dp)
            .testTag("tasbih_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.tasbih_title),
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp)
            )
            Text(
                text = stringResource(R.string.tasbih_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.tasbih_phrase_label),
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ManagePhrasesButton(onClick = { showPhraseManager = true })
                AddPhraseButton(onClick = { showAddPhrase = true })
            }
        }

        PhraseWheel(
            phrases = visibleOrder.map { phrases[it] },
            selectedPosition = visibleOrder.indexOf(state.phraseIndex),
            onSelect = { position -> viewModel.selectPhrase(visibleOrder[position]) }
        )

        if (showPhraseManager) {
            PhraseManagerDialog(
                phrases = phrases,
                visible = state.visiblePhrases,
                onToggle = viewModel::togglePhraseVisible,
                onDismiss = { showPhraseManager = false }
            )
        }

        if (showAddPhrase) {
            AddPhraseDialog(
                existingPhrases = canonicalPhrases,
                displayPhrases = phrases,
                onAdd = { text ->
                    viewModel.addCustomPhrase(text)
                    showAddPhrase = false
                },
                onDismiss = { showAddPhrase = false }
            )
        }

        Counter(
            phrase = phrase,
            count = state.count,
            target = state.target,
            isComplete = state.isComplete,
            countLabel = countLabel,
            onTap = {
                val completed = viewModel.tap()
                if (completed) feedback.complete() else feedback.tap()
            },
            onReset = viewModel::reset
        )

        Text(
            text = if (state.isComplete) {
                stringResource(R.string.tasbih_complete)
            } else {
                stringResource(R.string.tasbih_tap_hint)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )

        Text(
            text = stringResource(R.string.tasbih_target_label),
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
        )

        TargetWheel(
            selected = state.target,
            onSelect = viewModel::selectTarget
        )

        if (state.voice.enabled || state.voice.error != null || permissionDenied) {
            TasbihVoiceStatusBlock(
                state = state.voice,
                phrase = phrase,
                permissionDenied = permissionDenied,
                permanentlyDenied = permanentlyDenied,
                onGrant = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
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

        Spacer(modifier = Modifier.height(8.dp))
    }
}

/** Opens the add/remove editor for the dhikr shown in the picker. */
@Composable
private fun ManagePhrasesButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(38.dp)
            .testTag("tasbih_manage_phrases"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.primary,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = stringResource(R.string.tasbih_manage_phrases),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Opens the editor for a custom dhikr. */
@Composable
private fun AddPhraseButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(38.dp)
            .testTag("tasbih_add_phrase"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = stringResource(R.string.tasbih_add_phrase),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Asks for the text of a new dhikr; blank input cannot be added. */
@Composable
private fun AddPhraseDialog(
    existingPhrases: List<String>,
    displayPhrases: List<String>,
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    val canAdd = text.isNotBlank()
    val similar = if (canAdd) {
        TasbihPhraseSimilarity.find(text, existingPhrases)
    } else {
        emptyList()
    }
    val identical = similar.filter { it.relation == TasbihPhraseRelation.IDENTICAL }
    val related = similar.filter { it.relation != TasbihPhraseRelation.IDENTICAL }
    val label: (SimilarPhrase) -> String = { item ->
        displayPhrases.getOrElse(item.index) { item.text }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tasbih_add_phrase_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tasbih_add_phrase_field"),
                    label = { Text(stringResource(R.string.tasbih_add_phrase_label)) },
                    singleLine = true
                )
                Text(
                    text = stringResource(R.string.tasbih_add_phrase_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (identical.isNotEmpty()) {
                    Text(
                        text = stringResource(
                            R.string.tasbih_add_phrase_exists,
                            identical.joinToString(", ", transform = label)
                        ),
                        modifier = Modifier.testTag("tasbih_add_phrase_warning"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (related.isNotEmpty()) {
                    Text(
                        text = stringResource(
                            R.string.tasbih_add_phrase_similar,
                            related.joinToString(", ", transform = label)
                        ),
                        modifier = Modifier.testTag("tasbih_add_phrase_warning"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(text) }, enabled = canAdd) {
                Text(stringResource(R.string.tasbih_add_phrase_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/** Ticks the dhikr that appear in the picker; at least one always stays. */
@Composable
private fun PhraseManagerDialog(
    phrases: List<String>,
    visible: Set<Int>,
    onToggle: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tasbih_manage_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.tasbih_manage_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                phrases.forEachIndexed { index, label ->
                    val checked = index in visible
                    val canToggle = !checked || visible.size > 1
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = canToggle) { onToggle(index) }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = if (canToggle) {
                                { onToggle(index) }
                            } else {
                                null
                            }
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.tasbih_manage_done))
            }
        }
    )
}

/** Horizontally scrolling dhikr picker with a gold pill on the active phrase. */
@Composable
private fun PhraseWheel(phrases: List<String>, selectedPosition: Int, onSelect: (Int) -> Unit) {
    val listState = rememberLazyListState()
    LaunchedEffect(selectedPosition) {
        if (selectedPosition in phrases.indices) {
            listState.animateScrollToItem(selectedPosition)
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp),
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(phrases) { index, label ->
                val selected = index == selectedPosition
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                Color.Transparent
                            }
                        )
                        .clickable { onSelect(index) }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = if (selected) {
                            MaterialTheme.typography.titleSmall
                        } else {
                            MaterialTheme.typography.labelMedium
                        },
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun Counter(
    phrase: String,
    count: Int,
    target: Int?,
    isComplete: Boolean,
    countLabel: String,
    onTap: () -> Unit,
    onReset: () -> Unit
) {
    val progress = if (target == null) {
        0f
    } else {
        (count.toFloat() / target).coerceIn(0f, 1f)
    }
    val countStyle = MaterialTheme.typography.displayLarge.copy(
        fontSize = MaterialTheme.typography.displayLarge.fontSize * (68f / 44f)
    )
    val trackColor = MaterialTheme.colorScheme.outline
    val progressColor = if (isComplete) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.primary
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(312.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(292.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 7.dp.toPx()
                drawCircle(
                    color = trackColor,
                    radius = (size.minDimension - stroke) / 2f,
                    style = Stroke(width = stroke)
                )
                if (progress > 0f) {
                    drawArc(
                        color = progressColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
            }
            Surface(
                onClick = onTap,
                modifier = Modifier
                    .size(260.dp)
                    .semantics { contentDescription = countLabel },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = phrase,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Normal
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = NumberFormat.getIntegerInstance().format(count),
                        style = countStyle,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = target?.let {
                            stringResource(R.string.tasbih_target_progress, it)
                        } ?: stringResource(
                            R.string.tasbih_free
                        ),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Normal
                        ),
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
                    )
                }
            }
        }

        Surface(
            onClick = onReset,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 11.dp)
                .size(46.dp)
                .testTag("tasbih_reset"),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.primary,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = stringResource(R.string.tasbih_reset),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun TargetWheel(selected: Int?, onSelect: (Int?) -> Unit) {
    val targets = listOf<Int?>(100, 99, 33, null, 1000)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp),
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        val selectedIndex = targets.indexOf(selected)
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            targets.forEachIndexed { index, target ->
                val isSelected = selected == target
                val distance = if (selectedIndex == -1) 0 else abs(index - selectedIndex)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .widthIn(min = 56.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    Color.Transparent
                                }
                            )
                            .clickable { onSelect(target) }
                            .padding(horizontal = 8.dp)
                            .testTag("tasbih_target_${target ?: "free"}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = target?.let {
                                NumberFormat.getIntegerInstance().format(it)
                            } ?: stringResource(R.string.tasbih_free),
                            style = if (isSelected) {
                                MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp)
                            } else {
                                MaterialTheme.typography.labelMedium
                            },
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(
                                    alpha = when (distance) {
                                        0, 1 -> 0.75f
                                        else -> 0.35f
                                    }
                                )
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TasbihVoiceStatusBlock(
    state: TasbihVoiceUiState,
    phrase: String,
    permissionDenied: Boolean,
    permanentlyDenied: Boolean,
    onGrant: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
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
