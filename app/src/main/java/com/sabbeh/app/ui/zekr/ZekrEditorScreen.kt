@file:Suppress("LongMethod", "LongParameterList")

package com.sabbeh.app.ui.zekr

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabbeh.app.R

@Composable
fun ZekrEditorScreen(
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ZekrEditorViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("zekr_editor_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(
                if (state.zekrId == null) R.string.zekr_new_title else R.string.zekr_edit_title
            ),
            style = MaterialTheme.typography.headlineSmall
        )

        when {
            state.isLoading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            state.error == ZekrEditorError.NOT_FOUND -> {
                Text(
                    text = stringResource(R.string.book_not_found),
                    color = MaterialTheme.colorScheme.error
                )
            }
            else -> {
                OutlinedTextField(
                    value = state.arabicText,
                    onValueChange = viewModel::onArabicTextChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.zekr_arabic_label)) },
                    minLines = 4,
                    isError = state.error == ZekrEditorError.ARABIC_REQUIRED
                )
                OutlinedTextField(
                    value = state.translation,
                    onValueChange = viewModel::onTranslationChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.zekr_translation_label)) },
                    minLines = 2
                )
                OutlinedTextField(
                    value = state.explanation,
                    onValueChange = viewModel::onExplanationChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.zekr_explanation_label)) },
                    minLines = 2
                )
                OutlinedTextField(
                    value = state.sourceRef,
                    onValueChange = viewModel::onSourceRefChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.zekr_source_label)) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = state.repeatCount,
                    onValueChange = viewModel::onRepeatCountChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.zekr_repeat_label)) },
                    singleLine = true,
                    isError = state.error == ZekrEditorError.REPEAT_INVALID,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedTextField(
                    value = state.category,
                    onValueChange = viewModel::onCategoryChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.zekr_category_label)) },
                    singleLine = true
                )

                EditorError(state.error)

                Button(
                    onClick = viewModel::save,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.isSaving
                ) {
                    Text(stringResource(R.string.save))
                }
            }
        }
    }
}

@Composable
private fun EditorError(error: ZekrEditorError?) {
    val message = when (error) {
        ZekrEditorError.ARABIC_REQUIRED -> R.string.zekr_arabic_required
        ZekrEditorError.REPEAT_INVALID -> R.string.zekr_repeat_invalid
        ZekrEditorError.SAVE_FAILED -> R.string.save_failed
        ZekrEditorError.NOT_FOUND -> R.string.zekr_not_found
        null -> null
    }
    if (message != null) {
        Text(
            text = stringResource(message),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
