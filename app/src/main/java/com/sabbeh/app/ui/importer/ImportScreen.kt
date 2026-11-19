@file:Suppress("LongMethod", "LongParameterList")

package com.sabbeh.app.ui.importer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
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
import com.sabbeh.domain.importer.ImportError
import com.sabbeh.domain.importer.ImportFormat
import com.sabbeh.domain.importer.ImportIssue
import com.sabbeh.domain.importer.ImportPreview
import com.sabbeh.domain.importer.ImportWarning

@Composable
fun ImportScreen(
    onImported: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ImportViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(viewModel::load)
    }

    LaunchedEffect(state.importedBookId) {
        state.importedBookId?.let(onImported)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("import_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.import_title),
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = stringResource(R.string.import_supported_formats),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        val chooseFile: () -> Unit = {
            viewModel.reset()
            filePicker.launch(arrayOf("*/*"))
        }

        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            state.preview != null -> {
                ImportPreviewCard(
                    preview = state.preview!!,
                    isImporting = state.isImporting,
                    onConfirm = viewModel::confirm,
                    onChooseAnother = chooseFile
                )
            }
            state.issues.isNotEmpty() -> {
                ImportFailure(
                    issues = state.issues,
                    onChooseAnother = chooseFile
                )
            }
            else -> {
                Button(
                    onClick = chooseFile,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.import_choose_file))
                }
            }
        }
    }
}

@Composable
private fun ImportPreviewCard(
    preview: ImportPreview,
    isImporting: Boolean,
    onConfirm: () -> Unit,
    onChooseAnother: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.import_preview_title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(stringResource(R.string.import_file_label, preview.fileName))
            Text(stringResource(R.string.import_format_label, formatLabel(preview.format)))
            Text(stringResource(R.string.import_book_title_label, preview.bookTitle))
            preview.author?.takeIf(String::isNotBlank)?.let { author ->
                Text(stringResource(R.string.book_author_by, author))
            }
            Text(stringResource(R.string.import_azkar_count, preview.azkar.size))
            if (preview.warnings.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.import_warnings),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                preview.warnings.forEach { warning ->
                    Text(
                        text = stringResource(warning.messageRes()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            preview.azkar.take(PREVIEW_LIMIT).forEachIndexed { index, zekr ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${index + 1}. ${zekr.arabicText}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3
                    )
                    zekr.sourceRef?.takeIf(String::isNotBlank)?.let { source ->
                        Text(
                            text = source,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (preview.azkar.size > PREVIEW_LIMIT) {
                Text(
                    text = stringResource(
                        R.string.import_preview_more,
                        preview.azkar.size - PREVIEW_LIMIT
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onChooseAnother,
                    modifier = Modifier.weight(1f),
                    enabled = !isImporting
                ) {
                    Text(stringResource(R.string.import_choose_another))
                }
                Button(
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                    enabled = !isImporting
                ) {
                    Text(
                        stringResource(
                            if (isImporting) R.string.import_importing else R.string.import_confirm
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportFailure(issues: List<ImportIssue>, onChooseAnother: () -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.import_error_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error
            )
            issues.forEach { issue ->
                Text(
                    text = stringResource(issue.error.messageRes()),
                    style = MaterialTheme.typography.bodyMedium
                )
                issue.detail?.takeIf(String::isNotBlank)?.let { detail ->
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OutlinedButton(
                onClick = onChooseAnother,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.import_choose_another))
            }
        }
    }
}

@Composable
private fun formatLabel(format: ImportFormat): String = when (format) {
    ImportFormat.JSON -> stringResource(R.string.format_json)
    ImportFormat.TXT -> stringResource(R.string.format_txt)
    ImportFormat.CSV -> stringResource(R.string.format_csv)
}

private fun ImportError.messageRes(): Int = when (this) {
    ImportError.EMPTY_FILE -> R.string.import_error_empty
    ImportError.FILE_TOO_LARGE -> R.string.import_error_too_large
    ImportError.UNSUPPORTED_FORMAT -> R.string.import_error_unsupported
    ImportError.INVALID_JSON -> R.string.import_error_invalid_json
    ImportError.INVALID_CSV -> R.string.import_error_invalid_csv
    ImportError.MISSING_BOOK_TITLE -> R.string.import_error_missing_title
    ImportError.NO_AZKAR -> R.string.import_error_no_azkar
    ImportError.EMPTY_ARABIC_TEXT -> R.string.import_error_empty_text
    ImportError.INVALID_REPEAT_COUNT -> R.string.import_error_repeat
    ImportError.DUPLICATE_KEY -> R.string.import_error_duplicate
    ImportError.IO_ERROR -> R.string.import_error_io
}

private fun ImportWarning.messageRes(): Int = when (this) {
    ImportWarning.MISSING_SOURCE_REFERENCE -> R.string.import_warning_missing_source
    ImportWarning.CHAPTER_WITHOUT_TITLE -> R.string.import_warning_chapter_without_title
    ImportWarning.NESTED_STRUCTURE_FLATTENED -> R.string.import_warning_nested
}

private const val PREVIEW_LIMIT = 3
