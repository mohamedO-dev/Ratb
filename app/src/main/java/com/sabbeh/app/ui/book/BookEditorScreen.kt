@file:Suppress("LongMethod", "LongParameterList")

package com.sabbeh.app.ui.book

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabbeh.app.R

@Composable
fun BookEditorScreen(
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BookEditorViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.savedBookId) {
        if (state.savedBookId != null) onSaved()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("book_editor_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(
                if (state.bookId == null) {
                    R.string.book_editor_new_title
                } else {
                    R.string.book_editor_edit_title
                }
            ),
            style = MaterialTheme.typography.headlineSmall
        )

        when {
            state.isLoading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            state.error == BookEditorError.NOT_FOUND -> {
                Text(
                    text = stringResource(R.string.book_not_found),
                    color = MaterialTheme.colorScheme.error
                )
            }
            else -> {
                if (state.isBundled) {
                    Text(
                        text = stringResource(R.string.bundled_book_read_only),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = state.title,
                    onValueChange = viewModel::onTitleChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.book_title_label)) },
                    singleLine = true,
                    isError = state.error == BookEditorError.TITLE_REQUIRED,
                    enabled = !state.isBundled
                )
                OutlinedTextField(
                    value = state.author,
                    onValueChange = viewModel::onAuthorChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.book_author_label)) },
                    singleLine = true,
                    enabled = !state.isBundled
                )
                OutlinedTextField(
                    value = state.description,
                    onValueChange = viewModel::onDescriptionChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.book_description_label)) },
                    minLines = 3,
                    enabled = !state.isBundled
                )

                EditorError(state.error)

                Button(
                    onClick = viewModel::save,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.isSaving && !state.isBundled
                ) {
                    Text(stringResource(R.string.save))
                }
            }
        }
    }
}

@Composable
private fun EditorError(error: BookEditorError?) {
    val message = when (error) {
        BookEditorError.TITLE_REQUIRED -> R.string.book_title_required
        BookEditorError.SAVE_FAILED -> R.string.save_failed
        BookEditorError.NOT_FOUND -> R.string.book_not_found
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
